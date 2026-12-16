package com.codelink.app

/** Screen totals are separate from the reminder engine's current batch. */
class WorkspaceStats
private constructor(
    @JvmField val waiting: Int,
    @JvmField val running: Int,
    @JvmField val batchDone: Int,
    @JvmField val batchTotal: Int,
) {
    companion object {
        @JvmStatic
        fun from(items: List<ReminderState.Item>): WorkspaceStats {
            var waiting = 0
            var running = 0
            var done = 0
            var total = 0
            for (item in items) {
                if (item.status == "approval" || item.status == "input") waiting++
                if (item.status == "running") running++
                if (item.group == "B") {
                    total++
                    if (item.status == "completed") done++
                }
            }
            return WorkspaceStats(waiting, running, done, total)
        }
    }
}
