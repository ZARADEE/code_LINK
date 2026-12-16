package com.codelink.app

// Java consumes this field/method while Kotlin resolves a Java source and R.
class KotlinPeer {
    companion object {
        @JvmField val value = "Kotlin"
        @JvmStatic fun roundTrip(): String = JvmInteropTest.fromJava() + R.id.sample
    }
}
