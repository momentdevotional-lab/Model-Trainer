package dev.modeltrainer.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class ColabExecutor {
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    private val jsonType = "application/json; charset=utf-8".toMediaType()

    suspend fun runRemotePython(
        tunnelBaseUrl: String,
        bearerToken: String,
        pythonCode: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val base = tunnelBaseUrl.trim().trimEnd('/')
            require(base.startsWith("http://") || base.startsWith("https://")) {
                "Connect a valid Colab Tunnel URL first in Connect tab."
            }
            val payload = JSONObject().put("code", pythonCode).toString()
            val reqBuilder = Request.Builder()
                .url("$base/run")
                .post(payload.toRequestBody(jsonType))
            if (bearerToken.isNotBlank()) {
                reqBuilder.addHeader("Authorization", "Bearer ${bearerToken.trim()}")
            }
            http.newCall(reqBuilder.build()).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("Colab bridge HTTP ${resp.code}: ${body.take(260)}")
                val obj = runCatching { JSONObject(body) }.getOrNull()
                if (obj != null) {
                    val out = obj.optString("output")
                    val err = obj.optString("error")
                    buildString {
                        if (out.isNotBlank()) append(out)
                        if (err.isNotBlank()) {
                            if (isNotEmpty()) append("\n--- STDERR ---\n")
                            append(err)
                        }
                    }.ifBlank { "(executed with no output)" }
                } else body
            }
        }
    }

    fun buildNotebookJson(title: String, trainingCode: String): String {
        val setupCell = JSONObject()
            .put("cell_type", "code")
            .put("execution_count", JSONObject.NULL)
            .put("metadata", JSONObject())
            .put("outputs", JSONArray())
            .put(
                "source",
                JSONArray()
                    .put("!nvidia-smi\n")
                    .put("from google.colab import drive\n")
                    .put("drive.mount('/content/drive')\n")
            )

        val trainLines = JSONArray()
        trainingCode.lines().forEach { line -> trainLines.put("$line\n") }
        val trainCell = JSONObject()
            .put("cell_type", "code")
            .put("execution_count", JSONObject.NULL)
            .put("metadata", JSONObject())
            .put("outputs", JSONArray())
            .put("source", trainLines)

        return JSONObject()
            .put("nbformat", 4)
            .put("nbformat_minor", 5)
            .put(
                "metadata",
                JSONObject()
                    .put("colab", JSONObject().put("name", title).put("provenance", JSONArray()))
                    .put("kernelspec", JSONObject().put("name", "python3").put("display_name", "Python 3"))
                    .put("accelerator", "GPU")
            )
            .put("cells", JSONArray().put(setupCell).put(trainCell))
            .toString(2)
    }

    companion object {
        const val COLAB_BRIDGE_CELL = """# Run this cell ONCE in Google Colab to let Model Trainer execute training directly on this GPU
!pip install -q fastapi uvicorn pyngrok nest_asyncio
import io, contextlib, threading, nest_asyncio, uvicorn
from fastapi import FastAPI, Request
from pyngrok import ngrok

nest_asyncio.apply()
app = FastAPI()

@app.get("/")
def health():
    return {"status": "model-trainer-colab-ready"}

@app.post("/run")
async def run_code(req: Request):
    data = await req.json()
    code = data.get("code", "")
    buf = io.StringIO()
    err = ""
    try:
        with contextlib.redirect_stdout(buf), contextlib.redirect_stderr(buf):
            exec(code, globals())
    except Exception as e:
        err = repr(e)
    return {"output": buf.getvalue(), "error": err}

def start():
    uvicorn.run(app, host="0.0.0.0", port=8000)

threading.Thread(target=start, daemon=True).start()
public_url = ngrok.connect(8000).public_url
print("PASTE THIS URL INTO MODEL TRAINER -> CONNECT -> GOOGLE COLAB TUNNEL:", public_url)
"""
    }
}
