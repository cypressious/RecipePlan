package de.rakhman.cooking.states

/** The IDs of the recipes on the plan and the shopping list. */
data class PlanAndShop(val plan: List<Long>, val shop: List<Long>)

/** A change of the plan and shopping list. If [cookedId] isn't null, it also raised the cooked counter of that recipe. */
class PlanChange(private val before: PlanAndShop, private val after: PlanAndShop, val cookedId: Long?) {
    val isEmpty: Boolean get() = before == after && cookedId == null

    /** Reverts only this change in [current], so that what was changed since then, e.g. by another user, is kept. */
    fun undoIn(current: PlanAndShop) = PlanAndShop(
        plan = undo(before.plan, after.plan, current.plan),
        shop = undo(before.shop, after.shop, current.shop),
    )

    private fun undo(before: List<Long>, after: List<Long>, current: List<Long>): List<Long> {
        val added = after.toSet() - before.toSet()
        val removed = before.toSet() - after.toSet()
        val result = current.filterTo(mutableListOf()) { it !in added }
        before.forEachIndexed { index, id ->
            if (id in removed && id !in result) result.add(index.coerceAtMost(result.size), id)
        }
        return result
    }
}
