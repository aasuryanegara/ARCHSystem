package id.arch.system

import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.msfscc.FileAttributes
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.connection.Connection
import com.hierynomus.smbj.share.DiskShare
import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.Session
import java.io.InputStream
import java.io.OutputStream

data class Entry(val name: String, val dir: Boolean, val size: Long, val mtime: Long)

interface FileBackend {
    fun open()
    fun home(): String
    fun list(path: String): List<Entry>
    fun download(path: String, out: OutputStream)
    fun upload(input: InputStream, path: String)
    fun delete(path: String, dir: Boolean)
    fun mkdir(path: String)
    fun rename(from: String, to: String, dir: Boolean)
    fun close()
}

class SftpBackend(private val s: Server) : FileBackend {
    private var session: Session? = null
    private var ch: ChannelSftp? = null

    @Synchronized override fun open() {
        val ses = openSession(s); session = ses
        val c = ses.openChannel("sftp") as ChannelSftp
        c.connect(10000); ch = c
    }
    @Synchronized override fun home(): String = ch!!.home
    @Synchronized override fun list(path: String): List<Entry> {
        @Suppress("UNCHECKED_CAST")
        val v = ch!!.ls(path) as java.util.Vector<ChannelSftp.LsEntry>
        return v.filter { it.filename != "." && it.filename != ".." }
            .map { Entry(it.filename, it.attrs.isDir, it.attrs.size, it.attrs.mTime * 1000L) }
    }
    @Synchronized override fun download(path: String, out: OutputStream) { ch!!.get(path, out) }
    @Synchronized override fun upload(input: InputStream, path: String) { ch!!.put(input, path) }
    @Synchronized override fun delete(path: String, dir: Boolean) { if (dir) ch!!.rmdir(path) else ch!!.rm(path) }
    @Synchronized override fun mkdir(path: String) { ch!!.mkdir(path) }
    @Synchronized override fun rename(from: String, to: String, dir: Boolean) { ch!!.rename(from, to) }
    override fun close() { try { ch?.disconnect(); session?.disconnect() } catch (_: Exception) {} }
}

class SmbBackend(private val s: Server) : FileBackend {
    private var client: SMBClient? = null
    private var conn: Connection? = null
    private var share: DiskShare? = null

    private fun p(path: String) = path.trim('/').replace('/', '\\')

    @Synchronized override fun open() {
        require(s.smbShare.isNotBlank()) { "Nama share Samba belum diisi di pengaturan server (✎)." }
        val c = SMBClient(); client = c
        val cn = c.connect(s.host); conn = cn
        val user = s.smbUser.ifBlank { s.user }
        val pass = s.smbPass.ifBlank { s.password }
        val ses = cn.authenticate(AuthenticationContext(user, pass.toCharArray(), ""))
        share = ses.connectShare(s.smbShare) as DiskShare
    }
    override fun home(): String = "/"
    @Synchronized override fun list(path: String): List<Entry> =
        share!!.list(p(path))
            .filter { it.fileName != "." && it.fileName != ".." }
            .map {
                Entry(it.fileName,
                    (it.fileAttributes and FileAttributes.FILE_ATTRIBUTE_DIRECTORY.value) != 0L,
                    it.endOfFile, it.lastWriteTime.toEpochMillis())
            }
    @Synchronized override fun download(path: String, out: OutputStream) {
        share!!.openFile(p(path), setOf(AccessMask.GENERIC_READ), null, SMB2ShareAccess.ALL,
            SMB2CreateDisposition.FILE_OPEN, null).use { f -> f.inputStream.use { it.copyTo(out) } }
    }
    @Synchronized override fun upload(input: InputStream, path: String) {
        share!!.openFile(p(path), setOf(AccessMask.GENERIC_WRITE), null, SMB2ShareAccess.ALL,
            SMB2CreateDisposition.FILE_OVERWRITE_IF, null).use { f -> f.outputStream.use { input.copyTo(it) } }
    }
    @Synchronized override fun delete(path: String, dir: Boolean) {
        if (dir) share!!.rmdir(p(path), false) else share!!.rm(p(path))
    }
    @Synchronized override fun mkdir(path: String) { share!!.mkdir(p(path)) }
    @Synchronized override fun rename(from: String, to: String, dir: Boolean) {
        if (dir) share!!.openDirectory(p(from), setOf(AccessMask.DELETE), null, SMB2ShareAccess.ALL,
            SMB2CreateDisposition.FILE_OPEN, null).use { it.rename(p(to)) }
        else share!!.openFile(p(from), setOf(AccessMask.DELETE), null, SMB2ShareAccess.ALL,
            SMB2CreateDisposition.FILE_OPEN, null).use { it.rename(p(to)) }
    }
    override fun close() { try { share?.close(); conn?.close(); client?.close() } catch (_: Exception) {} }
}
