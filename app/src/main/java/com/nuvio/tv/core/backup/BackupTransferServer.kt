package com.nuvio.tv.core.backup

import fi.iki.elonen.NanoHTTPD
import java.io.File

internal enum class BackupTransferMode {
    DOWNLOAD,
    UPLOAD
}

internal class BackupTransferServer(
    private val mode: BackupTransferMode,
    private val downloadFileName: String = "monuvio-backup.monuviobak",
    private val downloadBytes: ByteArray = ByteArray(0),
    private val onUploaded: (name: String, bytes: ByteArray) -> Unit = { _, _ -> },
    port: Int = 0
) : NanoHTTPD(port) {

    override fun serve(session: IHTTPSession): Response {
        val uri = session.uri ?: "/"
        return when (mode) {
            BackupTransferMode.DOWNLOAD -> when (uri) {
                "/download" -> newFixedLengthResponse(
                    Response.Status.OK,
                    "application/octet-stream",
                    downloadBytes.inputStream(),
                    downloadBytes.size.toLong()
                ).apply {
                    addHeader("Content-Disposition", "attachment; filename=\"$downloadFileName\"")
                }
                else -> newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8", downloadHtml())
            }
            BackupTransferMode.UPLOAD -> when {
                session.method == Method.POST && uri == "/upload" -> handleUpload(session)
                else -> newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8", uploadHtml())
            }
        }
    }

    private fun handleUpload(session: IHTTPSession): Response {
        return runCatching {
            val files = mutableMapOf<String, String>()
            session.parseBody(files)
            val tmpPath = files["backup"]
                ?: return newFixedLengthResponse(
                    Response.Status.BAD_REQUEST,
                    "text/html; charset=utf-8",
                    resultHtml("No file received", "Please choose a MONuvio backup file and try again.", false)
                )
            val bytes = File(tmpPath).readBytes()
            val fileName = session.parameters["backup"]?.firstOrNull().orEmpty().ifBlank { "uploaded.monuviobak" }
            onUploaded(fileName, bytes)
            newFixedLengthResponse(
                Response.Status.OK,
                "text/html; charset=utf-8",
                resultHtml("Backup sent!", "Look at your TV screen to complete the restore.", true)
            )
        }.getOrElse { error ->
            newFixedLengthResponse(
                Response.Status.INTERNAL_ERROR,
                "text/html; charset=utf-8",
                resultHtml("Upload failed", error.message ?: "Unknown error", false)
            )
        }
    }

    private fun downloadHtml(): String = """
        <!doctype html>
        <html>
        <head>
          <meta charset="utf-8" />
          <meta name="viewport" content="width=device-width,initial-scale=1" />
          <title>MONuvio Backup</title>
          <style>
            body{margin:0;background:#0d1117;color:#f4f6fb;font-family:system-ui,-apple-system,sans-serif;display:flex;min-height:100vh;align-items:center;justify-content:center;padding:20px}
            .card{max-width:420px;width:100%;background:#171c26;border:1px solid rgba(255,255,255,.12);border-radius:18px;padding:28px;text-align:center}
            h1{margin:0 0 8px;font-size:22px}
            p{margin:0 0 22px;color:#aeb6c8;font-size:14px;line-height:1.45}
            .btn{display:inline-block;width:100%;box-sizing:border-box;background:#f4f6fb;color:#0d1117;text-decoration:none;font-weight:600;padding:14px 18px;border-radius:12px}
            .meta{margin-top:14px;font-size:12px;color:#828ca3;word-break:break-all}
          </style>
        </head>
        <body>
          <div class="card">
            <h1>MONuvio Backup</h1>
            <p>Save a safe copy of your TV backup file to your phone or computer.</p>
            <a class="btn" href="/download">Download backup</a>
            <div class="meta">$downloadFileName (${(downloadBytes.size / 1024).coerceAtLeast(1)} KB)</div>
          </div>
        </body>
        </html>
    """.trimIndent()

    private fun uploadHtml(): String = """
        <!doctype html>
        <html>
        <head>
          <meta charset="utf-8" />
          <meta name="viewport" content="width=device-width,initial-scale=1" />
          <title>Restore MONuvio</title>
          <style>
            body{margin:0;background:#0d1117;color:#f4f6fb;font-family:system-ui,-apple-system,sans-serif;display:flex;min-height:100vh;align-items:center;justify-content:center;padding:20px}
            .card{max-width:420px;width:100%;background:#171c26;border:1px solid rgba(255,255,255,.12);border-radius:18px;padding:28px;text-align:center}
            h1{margin:0 0 8px;font-size:22px}
            p{margin:0 0 20px;color:#aeb6c8;font-size:14px;line-height:1.45}
            input[type=file]{width:100%;margin-bottom:16px;padding:12px;border-radius:12px;background:#0f131b;border:1px dashed rgba(255,255,255,.22);color:#dce2ef;box-sizing:border-box}
            button{width:100%;background:#f4f6fb;color:#0d1117;border:0;font-weight:600;padding:14px 18px;border-radius:12px;font-size:15px}
          </style>
        </head>
        <body>
          <div class="card">
            <h1>Restore MONuvio</h1>
            <p>Choose a <b>.monuviobak</b> backup file to send to your TV over Wi-Fi.</p>
            <form method="post" action="/upload" enctype="multipart/form-data">
              <input type="file" name="backup" accept=".monuviobak,.json,application/octet-stream" required />
              <button type="submit">Send to TV</button>
            </form>
          </div>
        </body>
        </html>
    """.trimIndent()

    private fun resultHtml(title: String, message: String, ok: Boolean): String = """
        <!doctype html>
        <html>
        <head>
          <meta charset="utf-8" />
          <meta name="viewport" content="width=device-width,initial-scale=1" />
          <title>$title</title>
          <style>
            body{margin:0;background:#0d1117;color:#f4f6fb;font-family:system-ui,-apple-system,sans-serif;display:flex;min-height:100vh;align-items:center;justify-content:center;padding:20px}
            .card{max-width:420px;width:100%;background:#171c26;border:1px solid ${if (ok) "rgba(92,214,142,.4)" else "rgba(255,107,107,.4)"};border-radius:18px;padding:28px;text-align:center}
            h1{margin:0 0 8px;font-size:22px}
            p{margin:0;color:#aeb6c8;font-size:14px;line-height:1.45}
          </style>
        </head>
        <body>
          <div class="card">
            <h1>$title</h1>
            <p>$message</p>
          </div>
        </body>
        </html>
    """.trimIndent()
}
