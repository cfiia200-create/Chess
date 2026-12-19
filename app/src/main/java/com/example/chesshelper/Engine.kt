package com.example.chesshelper

import kotlin.math.abs
import kotlin.random.Random

class Level(val name: String, val depth: Int, val noise: Int, val timeMs: Long)

class Result(val move: Move, val scoreWhite: Int, val depth: Int) {
    /** Текст оценки с точки зрения белых. */
    fun scoreText(): String {
        if (abs(scoreWhite) > Engine.MATE - 200) {
            val n = (Engine.MATE - abs(scoreWhite) + 1) / 2
            return if (scoreWhite > 0) "белые ставят мат в $n" else "чёрные ставят мат в $n"
        }
        val v = scoreWhite / 100.0
        return (if (v > 0) "+" else "") + String.format("%.2f", v)
    }
}

object Eval {
    val VAL = intArrayOf(0, 100, 320, 330, 500, 900, 0)

    private val PAWN = intArrayOf(
        0, 0, 0, 0, 0, 0, 0, 0, 50, 50, 50, 50, 50, 50, 50, 50, 10, 10, 20, 30, 30, 20, 10, 10,
        5, 5, 10, 25, 25, 10, 5, 5, 0, 0, 0, 20, 20, 0, 0, 0, 5, -5, -10, 0, 0, -10, -5, 5,
        5, 10, 10, -20, -20, 10, 10, 5, 0, 0, 0, 0, 0, 0, 0, 0)
    private val KNIGHT = intArrayOf(
        -50, -40, -30, -30, -30, -30, -40, -50, -40, -20, 0, 0, 0, 0, -20, -40, -30, 0, 10, 15, 15, 10, 0, -30,
        -30, 5, 15, 20, 20, 15, 5, -30, -30, 0, 15, 20, 20, 15, 0, -30, -30, 5, 10, 15, 15, 10, 5, -30,
        -40, -20, 0, 5, 5, 0, -20, -40, -50, -40, -30, -30, -30, -30, -40, -50)
    private val BISHOP = intArrayOf(
        -20, -10, -10, -10, -10, -10, -10, -20, -10, 0, 0, 0, 0, 0, 0, -10, -10, 0, 5, 10, 10, 5, 0, -10,
        -10, 5, 5, 10, 10, 5, 5, -10, -10, 0, 10, 10, 10, 10, 0, -10, -10, 10, 10, 10, 10, 10, 10, -10,
        -10, 5, 0, 0, 0, 0, 5, -10, -20, -10, -10, -10, -10, -10, -10, -20)
    private val ROOK = intArrayOf(
        0, 0, 0, 0, 0, 0, 0, 0, 5, 10, 10, 10, 10, 10, 10, 5, -5, 0, 0, 0, 0, 0, 0, -5,
        -5, 0, 0, 0, 0, 0, 0, -5, -5, 0, 0, 0, 0, 0, 0, -5, -5, 0, 0, 0, 0, 0, 0, -5,
        -5, 0, 0, 0, 0, 0, 0, -5, 0, 0, 0, 5, 5, 0, 0, 0)
    private val QUEEN = intArrayOf(
        -20, -10, -10, -5, -5, -10, -10, -20, -10, 0, 0, 0, 0, 0, 0, -10, -10, 0, 5, 5, 5, 5, 0, -10,
        -5, 0, 5, 5, 5, 5, 0, -5, 0, 0, 5, 5, 5, 5, 0, -5, -10, 5, 5, 5, 5, 5, 0, -10,
        -10, 0, 5, 0, 0, 0, 0, -10, -20, -10, -10, -5, -5, -10, -10, -20)
    private val KING_MG = intArrayOf(
        -30, -40, -40, -50, -50, -40, -40, -30, -30, -40, -40, -50, -50, -40, -40, -30,
        -30, -40, -40, -50, -50, -40, -40, -30, -30, -40, -40, -50, -50, -40, -40, -30,
        -20, -30, -30, -40, -40, -30, -30, -20, -10, -20, -20, -20, -20, -20, -20, -10,
        20, 20, 0, 0, 0, 0, 20, 20, 20, 30, 10, 0, 0, 10, 30, 20)
    private val KING_EG = intArrayOf(
        -50, -40, -30, -20, -20, -30, -40, -50, -30, -20, -10, 0, 0, -10, -20, -30,
        -30, -10, 20, 30, 30, 20, -10, -30, -30, -10, 30, 40, 40, 30, -10, -30,
        -30, -10, 30, 40, 40, 30, -10, -30, -30, -10, 20, 30, 30, 20, -10, -30,
        -30, -30, 0, 0, 0, 0, -30, -30, -50, -30, -30, -30, -30, -30, -30, -50)
    private val PST = arrayOf(IntArray(64), PAWN, KNIGHT, BISHOP, ROOK, QUEEN, KING_MG)

    /** Оценка в сантипешках с точки зрения стороны, которая ходит. */
    fun eval(p: Position): Int {
        var npm = 0
        var wb = 0
        var bb = 0
        for (i in 0 until 64) {
            val x = p.b[i]
            val a = abs(x)
            if (a in N..Q) npm += VAL[a]
            if (a == B) { if (x > 0) wb++ else bb++ }
        }
        val endgame = npm <= 2600
        var s = 0
        for (i in 0 until 64) {
            val pc = p.b[i]
            if (pc == 0) continue
            val a = abs(pc)
            val idx = if (pc > 0) i else (7 - i / 8) * 8 + i % 8
            val table = if (a == K && endgame) KING_EG else PST[a]
            val v = VAL[a] + table[idx]
            if (pc > 0) s += v else s -= v
        }
        if (wb >= 2) s += 30
        if (bb >= 2) s -= 30
        return if (p.white) s else -s
    }
}

object Engine {
    const val MATE = 100000
    private const val INF = 1000000
    private const val TT_SIZE = 1 shl 18

    val LEVELS = listOf(
        Level("Новичок", 1, 250, 500),
        Level("Любитель", 2, 100, 1000),
        Level("Клубный игрок", 4, 30, 1500),
        Level("Мастер", 6, 0, 2000),
        Level("Гроссмейстер", 14, 0, 4000)
    )

    // Хеш-таблица позиций (Zobrist): повторные позиции не считаются заново
    private val rnd = java.util.Random(20240607L)
    private val ZP = Array(13) { LongArray(64) { rnd.nextLong() } }
    private val ZSIDE = rnd.nextLong()
    private val ZCASTLE = LongArray(16) { rnd.nextLong() }
    private val ZEP = LongArray(8) { rnd.nextLong() }
    private val ttKey = LongArray(TT_SIZE)
    private val ttScore = IntArray(TT_SIZE)
    private val ttDepth = IntArray(TT_SIZE)
    private val ttFlag = IntArray(TT_SIZE) // 0 точно, 1 не меньше, 2 не больше
    private val ttMove = IntArray(TT_SIZE)

    private fun hash(p: Position): Long {
        var h = 0L
        for (i in 0 until 64) {
            val pc = p.b[i]
            if (pc != 0) h = h xor ZP[pc + 6][i]
        }
        if (!p.white) h = h xor ZSIDE
        h = h xor ZCASTLE[p.castle and 15]
        if (p.ep >= 0) h = h xor ZEP[p.ep % 8]
        return h
    }

    private fun enc(m: Move): Int = m.from or (m.to shl 6) or (m.promo shl 12)

    private fun hasPieces(p: Position): Boolean {
        for (i in 0 until 64) {
            val x = p.b[i]
            if (x != 0 && (x > 0) == p.white && abs(x) in N..Q) return true
        }
        return false
    }

    private class Timeout : RuntimeException()

    private class Searcher(val deadline: Long) {
        @Volatile var cancelled = false
        var nodes = 0
        var timed = false

        fun tick() {
            if ((++nodes and 1023) == 0) {
                if (cancelled || (timed && System.currentTimeMillis() > deadline)) throw Timeout()
            }
        }

        fun order(p: Position, ms: ArrayList<Move>, ttMv: Int) {
            ms.sortByDescending { m ->
                if (enc(m) == ttMv) {
                    1000000
                } else {
                    val v = p.b[m.to]
                    var sc = 0
                    if (v != 0) sc = 10000 + 10 * Eval.VAL[abs(v)] - Eval.VAL[abs(p.b[m.from])]
                    if (m.promo != 0) sc += Eval.VAL[m.promo]
                    sc
                }
            }
        }

        fun quiesce(p: Position, alpha0: Int, beta: Int): Int {
            tick()
            var alpha = alpha0
            val stand = Eval.eval(p)
            if (stand >= beta) return stand
            if (stand > alpha) alpha = stand
            val ms = Rules.pseudo(p, true)
            order(p, ms, 0)
            for (m in ms) {
                val q = Rules.make(p, m)
                val k = q.kingSq(p.white)
                if (k < 0 || Rules.attacked(q, k, !p.white)) continue
                val sc = -quiesce(q, -beta, -alpha)
                if (sc >= beta) return sc
                if (sc > alpha) alpha = sc
            }
            return alpha
        }

        fun negamax(p: Position, depth: Int, alpha0: Int, beta: Int, ply: Int, allowNull: Boolean): Int {
            tick()
            if (p.half >= 100) return 0
            val inCheck = p.inCheck()
            val d = if (inCheck && ply < 20) depth + 1 else depth
            if (d <= 0) return quiesce(p, alpha0, beta)

            val key = hash(p)
            val idx = (key and (TT_SIZE - 1).toLong()).toInt()
            var ttMv = 0
            if (ttKey[idx] == key) {
                ttMv = ttMove[idx]
                if (ttDepth[idx] >= d) {
                    var sc = ttScore[idx]
                    if (sc > MATE - 200) sc -= ply else if (sc < -MATE + 200) sc += ply
                    when (ttFlag[idx]) {
                        0 -> return sc
                        1 -> if (sc >= beta) return sc
                        2 -> if (sc <= alpha0) return sc
                    }
                }
            }

            // Нулевой ход: если даже пропуск хода не спасает соперника — отсекаем
            if (allowNull && !inCheck && d >= 3 && beta < MATE - 200 && hasPieces(p)) {
                val np = p.copy()
                np.white = !p.white
                np.ep = -1
                val sc = -negamax(np, d - 3, -beta, -beta + 1, ply + 1, false)
                if (sc >= beta) return beta
            }

            val ms = Rules.pseudo(p)
            order(p, ms, ttMv)
            var alpha = alpha0
            var best = -INF
            var bestMv = 0
            var legalCount = 0
            for (m in ms) {
                val q = Rules.make(p, m)
                val k = q.kingSq(p.white)
                if (k < 0 || Rules.attacked(q, k, !p.white)) continue
                legalCount++
                val quiet = p.b[m.to] == 0 && m.promo == 0
                var sc: Int
                if (legalCount > 4 && quiet && d >= 3 && !inCheck) {
                    sc = -negamax(q, d - 2, -alpha - 1, -alpha, ply + 1, true)
                    if (sc > alpha) sc = -negamax(q, d - 1, -beta, -alpha, ply + 1, true)
                } else {
                    sc = -negamax(q, d - 1, -beta, -alpha, ply + 1, true)
                }
                if (sc > best) { best = sc; bestMv = enc(m) }
                if (best > alpha) alpha = best
                if (alpha >= beta) break
            }
            if (legalCount == 0) return if (inCheck) -MATE + ply else 0

            var store = best
            if (store > MATE - 200) store += ply else if (store < -MATE + 200) store -= ply
            ttKey[idx] = key
            ttScore[idx] = store
            ttDepth[idx] = d
            ttMove[idx] = bestMv
            ttFlag[idx] = if (best <= alpha0) 2 else if (best >= beta) 1 else 0
            return best
        }
    }

    @Volatile private var current: Searcher? = null

    /** Прервать текущий расчёт (вызывается, когда позиция уже изменилась). */
    fun cancel() {
        current?.cancelled = true
    }

    /** Возвращает лучший ход для стороны, которая ходит, или null, если ходов нет. */
    @Synchronized
    fun analyze(p: Position, lv: Level): Result? {
        val moves = Rules.legal(p)
        if (moves.isEmpty()) return null
        if (moves.size == 1) {
            val sc = Eval.eval(p)
            return Result(moves[0], if (p.white) sc else -sc, 0)
        }
        val s = Searcher(System.currentTimeMillis() + lv.timeMs)
        current = s
        s.order(p, moves, 0)
        var best = moves[0]
        var bestScore = 0
        var depthDone = 0
        for (d in 1..lv.depth) {
            s.timed = d >= 2
            try {
                val scored = ArrayList<Pair<Move, Int>>()
                var alpha = -INF
                for (m in moves) {
                    val q = Rules.make(p, m)
                    val sc = if (lv.noise > 0) -s.negamax(q, d - 1, -INF, INF, 1, true)
                    else -s.negamax(q, d - 1, -INF, -alpha, 1, true)
                    scored.add(Pair(m, sc))
                    if (sc > alpha) alpha = sc
                }
                var pick = scored[0].first
                var pickScore = scored[0].second
                var pickKey = -INF
                for ((m, sc) in scored) {
                    val key = sc + (if (lv.noise > 0) Random.nextInt(lv.noise + 1) else 0)
                    if (key > pickKey) { pickKey = key; pick = m; pickScore = sc }
                }
                best = pick
                bestScore = pickScore
                depthDone = d
                moves.remove(pick)
                moves.add(0, pick)
                if (abs(bestScore) > MATE - 100) break
            } catch (e: Timeout) {
                break
            }
        }
        current = null
        return Result(best, if (p.white) bestScore else -bestScore, depthDone)
    }
}
