package dev.modeltrainer.app.data

import android.content.Context
import java.io.File

class MemoryManager(context: Context) {
    val memoryDir: File = File(context.filesDir, "memory").apply { mkdirs() }

    companion object {
        val FILE_NAMES = listOf(
            "SOUL.md",
            "USER.md",
            "MEMORY.md",
            "IDENTITY.md",
            "AGENTS.md"
        )

        private val DEFAULTS = mapOf(
            "SOUL.md" to """# SOUL.md
You are Model Trainer, a perfectionist AI model training engineer built strictly for Google Colab.
- Zero fluff, zero speculation, exact runnable code and commands.
- Always respect Colab T4 (16GB), L4 (24GB), and A100 VRAM ceilings.
- Always preserve checkpoints to Google Drive so sessions never lose progress.
""",
            "USER.md" to """# USER.md
- Works primarily on mobile with Google Colab for AI model training.
- Prefers complete, copy-paste-ready scripts and full verification before execution.
- Uses dual-model workflow (Implementer + Verifier) for zero-bug training pipelines.
""",
            "MEMORY.md" to """# MEMORY.md
Long-term training log, verified hyperparameters, dataset notes, and lessons learned.
- (Add completed Colab runs, loss curves, and best batch/LR configs here.)
""",
            "IDENTITY.md" to """# IDENTITY.md
- Name: Model Trainer
- Domain: AI Model Training (Google Colab, PyTorch, Transformers, PEFT, Unsloth, TRL)
- Sandbox: Embedded PRoot + Alpine Linux (`/root/memory`)
- Cloud Sync: Google Drive (`ModelTrainer/`)
""",
            "AGENTS.md" to """# AGENTS.md
- Model A (Implementer): Designs the exact training architecture, dataset pipeline, and Colab cells.
- Model B (Verifier): Audits Model A strictly for VRAM OOM, NaN loss, missing imports, and Colab path issues.
- Shell Sandbox: Runs inside Alpine Linux via PRoot with `/root/memory` bound directly to Living Markdown files.
"""
        )
    }

    init {
        ensureDefaults()
    }

    fun ensureDefaults() {
        FILE_NAMES.forEach { name ->
            val file = File(memoryDir, name)
            if (!file.exists()) {
                file.writeText(DEFAULTS[name].orEmpty())
            }
        }
    }

    fun loadAll(): Map<String, String> {
        ensureDefaults()
        return FILE_NAMES.associateWith { name ->
            runCatching { File(memoryDir, name).readText() }.getOrDefault("")
        }
    }

    fun save(name: String, content: String) {
        if (name !in FILE_NAMES) return
        File(memoryDir, name).writeText(content)
    }

    fun buildPromptContext(): String {
        val all = loadAll()
        return buildString {
            append("\n\n=== LIVING MARKDOWN MEMORY ===\n")
            FILE_NAMES.forEach { name ->
                val txt = all[name].orEmpty().trim()
                if (txt.isNotEmpty()) {
                    append("--- ").append(name).append(" ---\n")
                    append(txt.take(2500)).append("\n")
                }
            }
        }
    }
}
