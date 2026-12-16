package com.codelink.app;

public final class JvmInteropTest {
    public static String fromJava() { return KotlinPeer.value; }
    public static void main(String[] args) {
        if (!"Kotlin7".equals(KotlinPeer.roundTrip()))
            throw new AssertionError("Java/Kotlin round trip and R reference");
        System.out.println("Java/Kotlin bidirectional calls and R reference passed");
    }
}
