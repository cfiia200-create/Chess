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
        for (i in 0 until 64) {
            val a = abs(p.b[i])
            if (a in N..Q) npm += VAL[a]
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
        return if (p.white) s else -s
    }
}

object Engine {
    const val MATE = 100000
    private const val INF = 1000000

    val LEVELS = listOf(
        Level("Новичок", 1, 250, 1000),
        Level("Любитель", 2, 100, 2000),
        Level("Клубный игрок", 3, 30, 4000),
        Level("Мастер", 4, 0, 6000),
        Level("Гроссмейстер", 9, 0, 9000)
    )

    private class Timeout : RuntimeException()

    private class Searcher(val deadline: Long) {
        var nodes = 0
        var timed = false

        fun tick() {
            if (timed && (++nodes and 1023) == 0 && System.currentTimeMillis() > deadline) throw Timeout()
        }

        fun order(p: Position, ms: ArrayList<Move>) {
            ms.sortByDescending { m ->
                val v = p.b[m.to]
                var sc = 0
                if (v != 0) sc = 10000 + 10 * Eval.VAL[abs(v)] - Eval.VAL[abs(p.b[m.from])]
                if (m.promo != 0) sc += Eval.VAL[m.promo]
                sc
            }
        }

        fun quiesce(p: Position, alpha0: Int, beta: Int): Int {
            tick()
            var alpha = alpha0
            val stand = Eval.eval(p)
            if (stand >= beta) return stand
            if (stand > alpha) alpha = stand
            val ms = Rules.legal(p, true)
            order(p, ms)
            for (m in ms) {
                val sc = -quiesce(Rules.make(p, m), -beta, -alpha)
                if (sc >= beta) return sc
                if (sc > alpha) alpha = sc
            }
            return alpha
        }

        fun negamax(p: Position, depth: Int, alpha0: Int, beta: Int, ply: Int): Int {
            tick()
            if (p.half >= 100) return 0
            val inCheck = p.inCheck()
            val d = if (inCheck && ply < 20) depth + 1 else depth
            if (d <= 0) return quiesce(p, alpha0, beta)
            val moves = Rules.legal(p)
            if (moves.isEmpty()) return if (inCheck) -MATE + ply else 0
            order(p, moves)
            var alpha = alpha0
            var best = -INF
            for (m in moves) {
                val sc = -negamax(Rules.make(p, m), d - 1, -beta, -alpha, ply + 1)
                if (sc > best) best = sc
                if (best > alpha) alpha = best
                if (alpha >= beta) break
            }
            return best
        }
    }

    /** Возвращает лучший ход для стороны, которая ходит, или null, если ходов нет. */
    fun analyze(p: Position, lv: Level): Result? {
        val moves = Rules.legal(p)
        if (moves.isEmpty()) return null
        val s = Searcher(System.currentTimeMillis() + lv.timeMs)
        var best = moves[0]
        var bestScore = 0
        var depthDone = 0
        if (moves.size == 1) {
            val sc = Eval.eval(p)
            return Result(moves[0], if (p.white) sc else -sc, 0)
        }
        for (d in 1..lv.depth) {
            s.timed = d >= 2
            try {
                val scored = ArrayList<Pair<Move, Int>>()
                var alpha = -INF
                for (m in moves) {
                    val q = Rules.make(p, m)
                    val sc = if (lv.noise > 0) -s.negamax(q, d - 1, -INF, INF, 1)
                    else -s.negamax(q, d - 1, -INF, -alpha, 1)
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
                // лучший ход — первым в следующей итерации
                moves.remove(pick)
                moves.add(0, pick)
                if (abs(bestScore) > MATE - 100) break
            } catch (e: Timeout) {
                break
            }
        }
        return Result(best, if (p.white) bestScore else -bestScore, depthDone)
    }
}
