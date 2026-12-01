package id.arch.system

import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import com.jcraft.jsch.ChannelShell
import java.io.InputStreamReader
import java.io.OutputStream

fun openSession(s: Server): Session {
    val jsch = JSch()
    if (s.privateKey.isNotBlank()) jsch.addIdentity("arch", s.privateKey.toByteArray(), null, null)
    val session = jsch.getSession(s.user, s.host, s.port)
    if (s.password.isNotEmpty()) session.setPassword(s.password)
    session.setConfig("StrictHostKeyChecking", "no")
    session.connect(10000)
    try {
        HostKeys.verify(s.host, s.port, session.hostKey.getFingerPrint(jsch))
    } catch (e: Exception) {
        session.disconnect(); throw e
    }
    return session
}

class ShellHolder {
    private var session: Session? = null
    private var channel: ChannelShell? = null
    private var os: OutputStream? = null

    fun run(s: Server, cols: Int, rows: Int, onChunk: (String) -> Unit) {
        val ses = openSession(s); session = ses
        val ch = ses.openChannel("shell") as ChannelShell
        ch.setPtyType("xterm-256color")
        ch.setPtySize(cols, rows, 0, 0)
        os = ch.outputStream
        val rd = InputStreamReader(ch.inputStream, "UTF-8")
        ch.connect(10000); channel = ch
        val buf = CharArray(4096)
        while (true) {
            val n = rd.read(buf)
            if (n < 0) break
            onChunk(String(buf, 0, n))
        }
        onChunk("\r\n[sesi ditutup]\r\n")
    }

    fun send(text: String) {
        Thread { try { os?.write(text.toByteArray()); os?.flush() } catch (_: Exception) {} }.start()
    }

    fun resize(cols: Int, rows: Int) {
        Thread { try { channel?.setPtySize(cols, rows, 0, 0) } catch (_: Exception) {} }.start()
    }

    fun close() {
        Thread { try { channel?.disconnect(); session?.disconnect() } catch (_: Exception) {} }.start()
    }
}
