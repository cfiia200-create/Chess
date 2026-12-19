package com.example.chesshelper

import kotlin.math.abs

const val P = 1
const val N = 2
const val B = 3
const val R = 4
const val Q = 5
const val K = 6

/** Клетки 0..63: индекс = строка*8 + столбец, строка 0 = восьмая горизонталь, столбец 0 = вертикаль a. */
class Move(val from: Int, val to: Int, val promo: Int = 0) {
    override fun toString(): String =
        Sq.name(from) + Sq.name(to) + (if (promo != 0) "?nbrqk"[promo].toString() else "")
}

object Sq {
    fun name(s: Int): String = "${'a' + s % 8}${8 - s / 8}"
}

class Position(
    val b: IntArray = IntArray(64),
    var white: Boolean = true,
    var castle: Int = 0, // 1=K 2=Q 4=k 8=q
    var ep: Int = -1,
    var half: Int = 0,
    var full: Int = 1
) {
    fun copy() = Position(b.copyOf(), white, castle, ep, half, full)

    fun kingSq(w: Boolean): Int {
        val k = if (w) K else -K
        for (i in 0 until 64) if (b[i] == k) return i
        return -1
    }

    fun inCheck(): Boolean {
        val k = kingSq(white)
        return k >= 0 && Rules.attacked(this, k, !white)
    }

    fun toFen(): String {
        val sb = StringBuilder()
        for (r in 0 until 8) {
            var empty = 0
            for (c in 0 until 8) {
                val pc = b[r * 8 + c]
                if (pc == 0) { empty++; continue }
                if (empty > 0) { sb.append(empty); empty = 0 }
                val ch = "?pnbrqk"[abs(pc)]
                sb.append(if (pc > 0) ch.uppercaseChar() else ch)
            }
            if (empty > 0) sb.append(empty)
            if (r < 7) sb.append('/')
        }
        sb.append(if (white) " w " else " b ")
        var cs = ""
        if (castle and 1 != 0) cs += "K"
        if (castle and 2 != 0) cs += "Q"
        if (castle and 4 != 0) cs += "k"
        if (castle and 8 != 0) cs += "q"
        sb.append(if (cs.isEmpty()) "-" else cs)
        sb.append(' ').append(if (ep < 0) "-" else Sq.name(ep))
        sb.append(' ').append(half).append(' ').append(full)
        return sb.toString()
    }

    companion object {
        const val START_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

        fun start(): Position = fromFen(START_FEN)!!

        fun fromFen(fen: String): Position? {
            try {
                val parts = fen.trim().split(Regex("\\s+"))
                val rows = parts[0].split("/")
                if (rows.size != 8) return null
                val p = Position()
                for (r in 0 until 8) {
                    var c = 0
                    for (ch in rows[r]) {
                        if (ch.isDigit()) {
                            c += ch.digitToInt()
                        } else {
                            val idx = "pnbrqk".indexOf(ch.lowercaseChar()) + 1
                            if (idx == 0 || c > 7) return null
                            p.b[r * 8 + c] = if (ch.isUpperCase()) idx else -idx
                            c++
                        }
                    }
                    if (c != 8) return null
                }
                p.white = parts.getOrElse(1) { "w" } != "b"
                val cs = parts.getOrElse(2) { "-" }
                if ('K' in cs) p.castle = p.castle or 1
                if ('Q' in cs) p.castle = p.castle or 2
                if ('k' in cs) p.castle = p.castle or 4
                if ('q' in cs) p.castle = p.castle or 8
                val ep = parts.getOrElse(3) { "-" }
                if (ep.length == 2) {
                    val col = ep[0] - 'a'
                    val row = 8 - (ep[1] - '0')
                    if (col in 0..7 && row in 0..7) p.ep = row * 8 + col
                }
                p.half = parts.getOrNull(4)?.toIntOrNull() ?: 0
                p.full = parts.getOrNull(5)?.toIntOrNull() ?: 1
                var wk = 0
                var bk = 0
                for (x in p.b) { if (x == K) wk++; if (x == -K) bk++ }
                if (wk != 1 || bk != 1) return null
                return p
            } catch (e: Exception) {
                return null
            }
        }
    }
}

object Rules {
    private val DR = intArrayOf(-1, 1, 0, 0, -1, -1, 1, 1) // 0..3 прямые, 4..7 диагонали
    private val DC = intArrayOf(0, 0, -1, 1, -1, 1, -1, 1)
    private val NR = intArrayOf(-2, -2, -1, -1, 1, 1, 2, 2)
    private val NC = intArrayOf(-1, 1, -2, 2, -2, 2, -1, 1)

    fun attacked(p: Position, sq: Int, byWhite: Boolean): Boolean {
        val r = sq / 8
        val c = sq % 8
        val pr = if (byWhite) r + 1 else r - 1
        val pawn = if (byWhite) P else -P
        if (pr in 0..7) {
            if (c > 0 && p.b[pr * 8 + c - 1] == pawn) return true
            if (c < 7 && p.b[pr * 8 + c + 1] == pawn) return true
        }
        val kn = if (byWhite) N else -N
        val kg = if (byWhite) K else -K
        for (i in 0 until 8) {
            val rr = r + NR[i]
            val cc = c + NC[i]
            if (rr in 0..7 && cc in 0..7 && p.b[rr * 8 + cc] == kn) return true
            val r2 = r + DR[i]
            val c2 = c + DC[i]
            if (r2 in 0..7 && c2 in 0..7 && p.b[r2 * 8 + c2] == kg) return true
        }
        val rk = if (byWhite) R else -R
        val bs = if (byWhite) B else -B
        val qn = if (byWhite) Q else -Q
        for (d in 0 until 8) {
            var rr = r + DR[d]
            var cc = c + DC[d]
            while (rr in 0..7 && cc in 0..7) {
                val x = p.b[rr * 8 + cc]
                if (x != 0) {
                    if (x == qn || (d < 4 && x == rk) || (d >= 4 && x == bs)) return true
                    break
                }
                rr += DR[d]
                cc += DC[d]
            }
        }
        return false
    }

    private fun addPawn(out: ArrayList<Move>, from: Int, to: Int, promo: Boolean) {
        if (promo) {
            out.add(Move(from, to, Q)); out.add(Move(from, to, R))
            out.add(Move(from, to, B)); out.add(Move(from, to, N))
        } else out.add(Move(from, to))
    }

    fun pseudo(p: Position, noisyOnly: Boolean = false): ArrayList<Move> {
        val out = ArrayList<Move>(48)
        val w = p.white
        for (s in 0 until 64) {
            val pc = p.b[s]
            if (pc == 0 || (pc > 0) != w) continue
            val r = s / 8
            val c = s % 8
            when (abs(pc)) {
                P -> {
                    val dir = if (w) -1 else 1
                    val startRow = if (w) 6 else 1
                    val lastRow = if (w) 0 else 7
                    val r1 = r + dir
                    if (r1 in 0..7) {
                        if (p.b[r1 * 8 + c] == 0 && (!noisyOnly || r1 == lastRow)) {
                            addPawn(out, s, r1 * 8 + c, r1 == lastRow)
                            if (r == startRow && !noisyOnly && p.b[(r + 2 * dir) * 8 + c] == 0)
                                out.add(Move(s, (r + 2 * dir) * 8 + c))
                        }
                        for (dc in intArrayOf(-1, 1)) {
                            val cc = c + dc
                            if (cc !in 0..7) continue
                            val t = r1 * 8 + cc
                            val tp = p.b[t]
                            if ((tp != 0 && (tp > 0) != w) || t == p.ep) addPawn(out, s, t, r1 == lastRow)
                        }
                    }
                }
                N, K -> {
                    val isN = abs(pc) == N
                    for (i in 0 until 8) {
                        val rr = r + (if (isN) NR[i] else DR[i])
                        val cc = c + (if (isN) NC[i] else DC[i])
                        if (rr !in 0..7 || cc !in 0..7) continue
                        val t = rr * 8 + cc
                        val tp = p.b[t]
                        if (tp == 0) { if (!noisyOnly) out.add(Move(s, t)) }
                        else if ((tp > 0) != w) out.add(Move(s, t))
                    }
                    if (!isN && !noisyOnly) castling(p, out, s)
                }
                else -> {
                    val a = abs(pc)
                    val from = if (a == B) 4 else 0
                    val to = if (a == R) 4 else 8
                    for (d in from until to) {
                        var rr = r + DR[d]
                        var cc = c + DC[d]
                        while (rr in 0..7 && cc in 0..7) {
                            val t = rr * 8 + cc
                            val tp = p.b[t]
                            if (tp == 0) { if (!noisyOnly) out.add(Move(s, t)) }
                            else { if ((tp > 0) != w) out.add(Move(s, t)); break }
                            rr += DR[d]
                            cc += DC[d]
                        }
                    }
                }
            }
        }
        return out
    }

    private fun castling(p: Position, out: ArrayList<Move>, s: Int) {
        val w = p.white
        val b = p.b
        if (w && s == 60) {
            if (p.castle and 1 != 0 && b[61] == 0 && b[62] == 0 && b[63] == R &&
                !attacked(p, 60, false) && !attacked(p, 61, false) && !attacked(p, 62, false)) out.add(Move(60, 62))
            if (p.castle and 2 != 0 && b[59] == 0 && b[58] == 0 && b[57] == 0 && b[56] == R &&
                !attacked(p, 60, false) && !attacked(p, 59, false) && !attacked(p, 58, false)) out.add(Move(60, 58))
        } else if (!w && s == 4) {
            if (p.castle and 4 != 0 && b[5] == 0 && b[6] == 0 && b[7] == -R &&
                !attacked(p, 4, true) && !attacked(p, 5, true) && !attacked(p, 6, true)) out.add(Move(4, 6))
            if (p.castle and 8 != 0 && b[3] == 0 && b[2] == 0 && b[1] == 0 && b[0] == -R &&
                !attacked(p, 4, true) && !attacked(p, 3, true) && !attacked(p, 2, true)) out.add(Move(4, 2))
        }
    }

    fun make(p: Position, m: Move): Position {
        val q = p.copy()
        val pc = q.b[m.from]
        val cap = q.b[m.to]
        val ap = abs(pc)
        q.b[m.to] = pc
        q.b[m.from] = 0
        if (ap == P) {
            if (m.to == p.ep && cap == 0 && m.from % 8 != m.to % 8) q.b[(m.from / 8) * 8 + m.to % 8] = 0
            if (m.promo != 0) q.b[m.to] = if (pc > 0) m.promo else -m.promo
        }
        if (ap == K && abs(m.to - m.from) == 2) {
            if (m.to > m.from) { q.b[m.to - 1] = q.b[m.to + 1]; q.b[m.to + 1] = 0 }
            else { q.b[m.to + 1] = q.b[m.to - 2]; q.b[m.to - 2] = 0 }
        }
        for (sq in intArrayOf(m.from, m.to)) {
            when (sq) {
                60 -> q.castle = q.castle and 3.inv()
                4 -> q.castle = q.castle and 12.inv()
                56 -> q.castle = q.castle and 2.inv()
                63 -> q.castle = q.castle and 1.inv()
                0 -> q.castle = q.castle and 8.inv()
                7 -> q.castle = q.castle and 4.inv()
            }
        }
        q.ep = if (ap == P && abs(m.to - m.from) == 16) (m.from + m.to) / 2 else -1
        q.half = if (ap == P || cap != 0) 0 else p.half + 1
        if (!p.white) q.full = p.full + 1
        q.white = !p.white
        return q
    }

    fun legal(p: Position, noisyOnly: Boolean = false): ArrayList<Move> {
        val res = ArrayList<Move>()
        for (m in pseudo(p, noisyOnly)) {
            val q = make(p, m)
            val k = q.kingSq(p.white)
            if (k >= 0 && !attacked(q, k, !p.white)) res.add(m)
        }
        return res
    }
}
