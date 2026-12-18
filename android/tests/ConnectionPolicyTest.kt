package com.codelink.app

object ConnectionPolicyTest {
    @JvmStatic fun main(args: Array<String>) {
        val policy = ConnectionPolicy()
        check(policy.candidates() == listOf("Remote", "USB", "Wi-Fi", "Bluetooth"))
        policy.order = listOf("USB", "Bluetooth", "USB", "invalid")
        check(policy.order == listOf("USB", "Bluetooth", "Remote", "Wi-Fi"))
        policy.disabled = setOf("Bluetooth", "Remote", "invalid")
        check(policy.candidates() == listOf("USB", "Wi-Fi"))
        policy.selection = "Remote"
        repeat(8) { check(policy.candidates() == listOf("Remote")) }
        val restored = ConnectionPolicy(policy.save())
        check(restored.selection == "Remote")
        check(restored.order == policy.order && restored.disabled == policy.disabled)
        restored.selection = "Auto"
        check(restored.candidates() == listOf("USB", "Wi-Fi"))
        restored.disabled = ConnectionPolicy.DEFAULT_ORDER.toSet()
        check(restored.candidates().isEmpty())
        restored.selection = "USB"
        check(restored.candidates() == listOf("USB"))
        check(ConnectionPolicy("invalid").candidates() == ConnectionPolicy.DEFAULT_ORDER)
        check(ConnectionPolicy("{\"selection\":\"invalid\",\"order\":[\"Wi-Fi\",\"invalid\"]}").order == listOf("Wi-Fi", "Remote", "USB", "Bluetooth"))
        check((0..6).map(ConnectionPolicy::retryDelay) == listOf(1000L,2000L,4000L,8000L,16000L,30000L,30000L))
        check(ConnectionPolicy.attemptTimeout("Remote") == 15000L)
        println("Connection policy: order, disabled channels, fixed retries, persistence, migration, deadlines and backoff passed")
    }
}
