package id.arch.system

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle

const val DEF_FG = 0xFFE6F2C0.toInt()
private const val OPAQUE_BLACK = 0xFF000000.toInt()

private val PALETTE = longArrayOf(
    0xFF000000, 0xFFCD3131, 0xFF0DBC79, 0xFFE5E510, 0xFF2472C8, 0xFFBC3FBC, 0xFF11A8CD, 0xFFE5E5E5,
    0xFF666666, 0xFFF14C4C, 0xFF23D18B, 0xFFF5F543, 0xFF3B8EEA, 0xFFD670D6, 0xFF29B8DB, 0xFFFFFFFF
).map { it.toInt() }.toIntArray()

private fun color256(n: Int): Int = when {
    n < 16 -> PALETTE[n]
    n < 232 -> {
        val c = n - 16
        fun lv(v: Int) = if (v == 0) 0 else 55 + v * 40
        (0xFF shl 24) or (lv(c / 36) shl 16) or (lv((c / 6) % 6) shl 8) or lv(c % 6)
    }
    else -> { val g = 8 + (n - 232) * 10; (0xFF shl 24) or (g shl 16) or (g shl 8) or g }
}

class Emulator(var cols: Int, var rows: Int) {
    private var ch = Array(rows) { CharArray(cols) { ' ' } }
    private var fg = Array(rows) { IntArray(cols) }
    private var bg = Array(rows) { IntArray(cols) }
    private var cx = 0
    private var cy = 0
    private var sx = 0
    private var sy = 0
    private var top = 0
    private var bottom = rows - 1
    private var cfg = 0
    private var cbg = 0
    private var inv = false
    private var st = 0
    private val params = StringBuilder()
    var alt = false
        private set
    private var mainCh: Array<CharArray>? = null
    private var mainFg: Array<IntArray>? = null
    private var mainBg: Array<IntArray>? = null
    private var mainCx = 0
    private var mainCy = 0
    private val scrollback = ArrayDeque<AnnotatedString>()

    fun feed(s: String) { synchronized(this) { for (c in s) put(c) } }

    fun resize(nc: Int, nr: Int) {
        synchronized(this) {
            if (nc == cols && nr == rows) return
            val nch = Array(nr) { CharArray(nc) { ' ' } }
            val nfg = Array(nr) { IntArray(nc) }
            val nbg = Array(nr) { IntArray(nc) }
            val shift = if (cy >= nr) cy - nr + 1 else 0
            for (r in 0 until minOf(rows - shift, nr)) for (c in 0 until minOf(cols, nc)) {
                nch[r][c] = ch[r + shift][c]; nfg[r][c] = fg[r + shift][c]; nbg[r][c] = bg[r + shift][c]
            }
            ch = nch; fg = nfg; bg = nbg
            cy -= shift; cols = nc; rows = nr
            cx = minOf(cx, nc - 1); cy = cy.coerceIn(0, nr - 1)
            top = 0; bottom = nr - 1
            mainCh = null; mainFg = null; mainBg = null
        }
    }

    private fun build(c: CharArray, f: IntArray, b: IntArray, cur: Int): AnnotatedString {
        var end = c.size
        while (end > 0 && c[end - 1] == ' ' && b[end - 1] == 0 && end - 1 != cur) end--
        if (cur in 0 until c.size && end <= cur) end = cur + 1
        return buildAnnotatedString {
            var i = 0
            while (i < end) {
                val isCur = i == cur
                val fi = f[i]
                val bi = b[i]
                var j = i + 1
                if (!isCur) while (j < end && j != cur && f[j] == fi && b[j] == bi) j++
                val fc = if (isCur) Color.Black else Color(if (fi == 0) DEF_FG else fi)
                val bc = if (isCur) Lime else if (bi == 0) Color.Unspecified else Color(bi)
                withStyle(SpanStyle(color = fc, background = bc)) { append(String(c, i, j - i)) }
                i = j
            }
        }
    }

    fun snapshot(): AnnotatedString = synchronized(this) {
        buildAnnotatedString {
            if (!alt) scrollback.forEach { append(it); append("\n") }
            for (r in 0 until rows) {
                append(build(ch[r], fg[r], bg[r], if (r == cy) minOf(cx, cols - 1) else -1))
                if (r < rows - 1) append("\n")
            }
        }
    }

    private fun clear(r: Int, from: Int, to: Int) {
        for (c in from..minOf(to, cols - 1)) { ch[r][c] = ' '; fg[r][c] = 0; bg[r][c] = 0 }
    }

    private fun scrollUp(n: Int, a: Int = top, b: Int = bottom) {
        repeat(n) {
            if (a == 0 && !alt && b == rows - 1) {
                scrollback.addLast(build(ch[0], fg[0], bg[0], -1))
                if (scrollback.size > 2000) scrollback.removeFirst()
            }
            val rc = ch[a]; val rf = fg[a]; val rb = bg[a]
            for (r in a until b) { ch[r] = ch[r + 1]; fg[r] = fg[r + 1]; bg[r] = bg[r + 1] }
            ch[b] = rc; fg[b] = rf; bg[b] = rb
            clear(b, 0, cols - 1)
        }
    }

    private fun scrollDown(n: Int, a: Int = top, b: Int = bottom) {
        repeat(n) {
            val rc = ch[b]; val rf = fg[b]; val rb = bg[b]
            for (r in b downTo a + 1) { ch[r] = ch[r - 1]; fg[r] = fg[r - 1]; bg[r] = bg[r - 1] }
            ch[a] = rc; fg[a] = rf; bg[a] = rb
            clear(a, 0, cols - 1)
        }
    }

    private fun lineFeed() { if (cy == bottom) scrollUp(1) else if (cy < rows - 1) cy++ }

    private fun printCh(c: Char) {
        if (cx >= cols) { cx = 0; lineFeed() }
        ch[cy][cx] = c
        fg[cy][cx] = if (inv) (if (cbg == 0) OPAQUE_BLACK else cbg) else cfg
        bg[cy][cx] = if (inv) (if (cfg == 0) DEF_FG else cfg) else cbg
        cx++
    }

    private fun put(c: Char) {
        when (st) {
            0 -> when {
                c == '\u001b' -> st = 1
                c == '\n' || c == '\u000b' || c == '\u000c' -> lineFeed()
                c == '\r' -> cx = 0
                c == '\b' -> if (cx > 0) cx--
                c == '\t' -> cx = minOf(cols - 1, (cx / 8 + 1) * 8)
                c < ' ' -> {}
                else -> printCh(c)
            }
            1 -> when (c) {
                '[' -> { params.clear(); st = 2 }
                ']' -> st = 3
                '(', ')', '*', '+' -> st = 4
                '7' -> { sx = cx; sy = cy; st = 0 }
                '8' -> { cx = sx; cy = sy; st = 0 }
                'M' -> { if (cy == top) scrollDown(1) else if (cy > 0) cy--; st = 0 }
                'D' -> { lineFeed(); st = 0 }
                'E' -> { cx = 0; lineFeed(); st = 0 }
                'c' -> { reset(); st = 0 }
                else -> st = 0
            }
            2 -> if (c in '@'..'~') { csi(c); st = 0 } else if (c >= ' ') params.append(c)
            3 -> if (c == '\u0007') st = 0 else if (c == '\u001b') st = 5
            else -> st = 0
        }
    }

    private fun reset() {
        for (r in 0 until rows) clear(r, 0, cols - 1)
        cx = 0; cy = 0; top = 0; bottom = rows - 1; cfg = 0; cbg = 0; inv = false
    }

    private fun setAlt(on: Boolean) {
        if (on && !alt) {
            mainCh = ch; mainFg = fg; mainBg = bg; mainCx = cx; mainCy = cy
            ch = Array(rows) { CharArray(cols) { ' ' } }
            fg = Array(rows) { IntArray(cols) }
            bg = Array(rows) { IntArray(cols) }
            alt = true; cx = 0; cy = 0
        } else if (!on && alt) {
            val a = mainCh; val b = mainFg; val c = mainBg
            if (a != null && b != null && c != null) { ch = a; fg = b; bg = c; cx = mainCx; cy = mainCy }
            alt = false
        }
        top = 0; bottom = rows - 1
    }

    private fun csi(c: Char) {
        val raw = params.toString()
        val priv = raw.startsWith("?")
        val nums = raw.removePrefix("?").split(';').map { it.toIntOrNull() }
        fun p(i: Int, d: Int) = nums.getOrNull(i) ?: d
        fun n1() = maxOf(1, p(0, 1))
        when (c) {
            'A' -> cy = maxOf(0, cy - n1())
            'B' -> cy = minOf(rows - 1, cy + n1())
            'C' -> cx = minOf(cols - 1, cx + n1())
            'D' -> cx = maxOf(0, cx - n1())
            'E' -> { cy = minOf(rows - 1, cy + n1()); cx = 0 }
            'F' -> { cy = maxOf(0, cy - n1()); cx = 0 }
            'G' -> cx = (n1() - 1).coerceIn(0, cols - 1)
            'H', 'f' -> { cy = (maxOf(1, p(0, 1)) - 1).coerceIn(0, rows - 1); cx = (maxOf(1, p(1, 1)) - 1).coerceIn(0, cols - 1) }
            'd' -> cy = (n1() - 1).coerceIn(0, rows - 1)
            'J' -> when (p(0, 0)) {
                0 -> { clear(cy, minOf(cx, cols - 1), cols - 1); for (r in cy + 1 until rows) clear(r, 0, cols - 1) }
                1 -> { for (r in 0 until cy) clear(r, 0, cols - 1); clear(cy, 0, minOf(cx, cols - 1)) }
                else -> for (r in 0 until rows) clear(r, 0, cols - 1)
            }
            'K' -> when (p(0, 0)) {
                0 -> clear(cy, minOf(cx, cols - 1), cols - 1)
                1 -> clear(cy, 0, minOf(cx, cols - 1))
                else -> clear(cy, 0, cols - 1)
            }
            'L' -> if (cy in top..bottom) scrollDown(n1(), cy, bottom)
            'M' -> if (cy in top..bottom) scrollUp(n1(), cy, bottom)
            'S' -> scrollUp(n1())
            'T' -> scrollDown(n1())
            'P' -> {
                val n = n1(); val x = minOf(cx, cols - 1)
                for (i in x until cols) {
                    val s = i + n
                    ch[cy][i] = if (s < cols) ch[cy][s] else ' '
                    fg[cy][i] = if (s < cols) fg[cy][s] else 0
                    bg[cy][i] = if (s < cols) bg[cy][s] else 0
                }
            }
            '@' -> {
                val n = n1(); val x = minOf(cx, cols - 1)
                for (i in cols - 1 downTo x) {
                    val s = i - n
                    ch[cy][i] = if (s >= x) ch[cy][s] else ' '
                    fg[cy][i] = if (s >= x) fg[cy][s] else 0
                    bg[cy][i] = if (s >= x) bg[cy][s] else 0
                }
            }
            'X' -> clear(cy, minOf(cx, cols - 1), minOf(cols - 1, cx + n1() - 1))
            'm' -> sgr(nums.map { it ?: 0 }.ifEmpty { listOf(0) })
            'r' -> {
                top = (maxOf(1, p(0, 1)) - 1).coerceIn(0, rows - 1)
                bottom = (p(1, rows) - 1).coerceIn(top, rows - 1)
                cx = 0; cy = 0
            }
            's' -> { sx = cx; sy = cy }
            'u' -> { cx = sx; cy = sy }
            'h', 'l' -> if (priv) nums.forEach { if (it == 1049 || it == 47 || it == 1047) setAlt(c == 'h') }
        }
    }

    private fun sgr(a: List<Int>) {
        var i = 0
        while (i < a.size) {
            val v = a[i]
            when {
                v == 0 -> { cfg = 0; cbg = 0; inv = false }
                v == 7 -> inv = true
                v == 27 -> inv = false
                v in 30..37 -> cfg = PALETTE[v - 30]
                v == 39 -> cfg = 0
                v in 40..47 -> cbg = PALETTE[v - 40]
                v == 49 -> cbg = 0
                v in 90..97 -> cfg = PALETTE[v - 90 + 8]
                v in 100..107 -> cbg = PALETTE[v - 100 + 8]
                v == 38 || v == 48 -> {
                    var col: Int? = null
                    if (a.getOrNull(i + 1) == 5) { col = color256(a.getOrNull(i + 2) ?: 0); i += 2 }
                    else if (a.getOrNull(i + 1) == 2) {
                        col = (0xFF shl 24) or ((a.getOrNull(i + 2) ?: 0) shl 16) or
                            ((a.getOrNull(i + 3) ?: 0) shl 8) or (a.getOrNull(i + 4) ?: 0)
                        i += 4
                    }
                    if (col != null) { if (v == 38) cfg = col else cbg = col }
                }
            }
            i++
        }
    }
}
