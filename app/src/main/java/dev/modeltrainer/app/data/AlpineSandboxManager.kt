package dev.modeltrainer.app.data

import android.content.Context
import android.system.Os
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream

class AlpineSandboxManager(private val context: Context) {
    val rootfsDir = File(context.filesDir, "alpine_rootfs")
    private val readyMarker = File(rootfsDir, ".mt_alpine_ready")
    private val nativeDir = File(context.applicationInfo.nativeLibraryDir)
    val prootBin = File(nativeDir, "libproot.so")
    val loaderBin = File(nativeDir, "libproot-loader.so")
    val loader32Bin = File(nativeDir, "libproot-loader32.so")

    fun isInstalled(): Boolean = readyMarker.exists() && File(rootfsDir, "bin/sh").exists()
    fun hasProotBinary(): Boolean = prootBin.exists() && loaderBin.exists()

    suspend fun ensureExtracted(onProgress: (String) -> Unit): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            if (isInstalled()) return@runCatching "Alpine Linux already ready."
            onProgress("Extracting embedded Alpine Linux rootfs...")
            rootfsDir.mkdirs()

            context.assets.open("alpine-minirootfs.tar").use { raw ->
                extractPosixTar(BufferedInputStream(raw, 65536), rootfsDir)
            }

            // Configure DNS so apk / pip / curl work inside Alpine
            val etcDir = File(rootfsDir, "etc").apply { mkdirs() }
            File(etcDir, "resolv.conf").writeText("nameserver 1.1.1.1\nnameserver 8.8.8.8\n")
            File(etcDir, "hostname").writeText("model-trainer\n")

            // Ensure standard mount points exist
            listOf("proc", "sys", "dev", "tmp", "root/memory").forEach {
                File(rootfsDir, it).mkdirs()
            }

            readyMarker.writeText("ok")
            onProgress("Alpine Linux extracted.")
            "Alpine Linux ready (PRoot: ${if (hasProotBinary()) "found" else "missing"})."
        }
    }

    fun buildProotProcess(
        command: String,
        memoryDir: File,
        scriptFile: File
    ): Process {
        scriptFile.writeText(command)
        scriptFile.setReadable(true, false)
        scriptFile.setExecutable(true, false)

        val pb = ProcessBuilder(
            prootBin.absolutePath,
            "--kill-on-exit",
            "--link2symlink",
            "-0",
            "-r", rootfsDir.absolutePath,
            "-b", "/dev",
            "-b", "/proc",
            "-b", "/sys",
            "-b", "${memoryDir.absolutePath}:/root/memory",
            "-b", "${scriptFile.parentFile?.absolutePath ?: context.cacheDir.absolutePath}:/tmp",
            "-w", "/root",
            "/usr/bin/env",
            "-i",
            "HOME=/root",
            "TERM=xterm-256color",
            "PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin",
            "/bin/sh",
            "/tmp/${scriptFile.name}"
        )

        val env = pb.environment()
        env["PROOT_TMP_DIR"] = context.cacheDir.absolutePath
        env["PROOT_LOADER"] = loaderBin.absolutePath
        if (loader32Bin.exists()) {
            env["PROOT_LOADER_32"] = loader32Bin.absolutePath
        }
        pb.redirectErrorStream(true)
        return pb.start()
    }

    private fun extractPosixTar(input: InputStream, destDir: File) {
        val header = ByteArray(512)
        val buf = ByteArray(32768)
        while (true) {
            val readHeader = readFully(input, header)
            if (readHeader < 512) break
            if (header.all { it == 0.toByte() }) break

            val name = readCString(header, 0, 100)
            val prefix = readCString(header, 345, 155)
            val fullName = if (prefix.isNotEmpty()) "$prefix/$name" else name
            if (fullName.isBlank()) continue

            val mode = readOctal(header, 100, 8)
            val size = readOctal(header, 124, 12)
            val typeFlag = header[156].toInt().toChar()
            val linkName = readCString(header, 157, 100)

            val cleanPath = fullName.removePrefix("./").removePrefix("/")
            if (cleanPath.contains("..")) {
                skipPadding(input, size)
                continue
            }
            val outFile = File(destDir, cleanPath)

            when (typeFlag) {
                '5' -> outFile.mkdirs()
                '2' -> {
                    outFile.parentFile?.mkdirs()
                    if (outFile.exists()) outFile.delete()
                    runCatching { Os.symlink(linkName, outFile.absolutePath) }
                }
                '1' -> {
                    outFile.parentFile?.mkdirs()
                    val target = File(destDir, linkName.removePrefix("./").removePrefix("/"))
                    if (target.exists() && !outFile.exists()) {
                        runCatching { Os.link(target.absolutePath, outFile.absolutePath) }
                    }
                }
                '0', '\u0000' -> {
                    outFile.parentFile?.mkdirs()
                    FileOutputStream(outFile).use { fos ->
                        var remaining = size
                        while (remaining > 0L) {
                            val toRead = minOf(remaining, buf.size.toLong()).toInt()
                            val n = input.read(buf, 0, toRead)
                            if (n <= 0) break
                            fos.write(buf, 0, n)
                            remaining -= n
                        }
                    }
                    if ((mode and 0b001001001L) != 0L) {
                        outFile.setExecutable(true, false)
                    }
                    val pad = ((512 - (size % 512)) % 512).toInt()
                    if (pad > 0) skipExact(input, pad.toLong())
                }
                else -> skipPadding(input, size)
            }
        }
    }

    private fun readFully(input: InputStream, dst: ByteArray): Int {
        var total = 0
        while (total < dst.size) {
            val n = input.read(dst, total, dst.size - total)
            if (n <= 0) break
            total += n
        }
        return total
    }

    private fun skipPadding(input: InputStream, size: Long) {
        val total = size + ((512 - (size % 512)) % 512)
        if (total > 0) skipExact(input, total)
    }

    private fun skipExact(input: InputStream, count: Long) {
        var remaining = count
        val trash = ByteArray(8192)
        while (remaining > 0L) {
            val n = input.read(trash, 0, minOf(remaining, trash.size.toLong()).toInt())
            if (n <= 0) break
            remaining -= n
        }
    }

    private fun readCString(arr: ByteArray, offset: Int, len: Int): String {
        var end = offset
        val limit = offset + len
        while (end < limit && arr[end] != 0.toByte()) end++
        return String(arr, offset, end - offset, Charsets.UTF_8).trim()
    }

    private fun readOctal(arr: ByteArray, offset: Int, len: Int): Long {
        val s = readCString(arr, offset, len).trim()
        if (s.isEmpty()) return 0L
        return runCatching { s.toLong(8) }.getOrDefault(0L)
    }
}
