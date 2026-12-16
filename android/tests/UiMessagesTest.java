package com.codelink.app;

/** A host can use a different language; only known product messages translate. */
public final class UiMessagesTest {
    private static void equal(String expected, String actual) {
        if (!expected.equals(actual)) throw new AssertionError(expected + " != " + actual);
    }

    public static void main(String[] args) {
        boolean english = args.length > 0 && args[0].equals("en");
        equal(english ? "Bluetooth" : "蓝牙", UiMessages.server("蓝牙"));
        equal("Bluetooth", UiMessages.server("Bluetooth"));
        equal("", UiMessages.server(""));
        String terminal = "用户终端 $HOME ${command} \\\"\n\u001b[31m输出 😀";
        equal(terminal, UiMessages.server(terminal));
        System.out.println("Cross-language messages and untouched user output passed: " + (english ? "en" : "zh-CN"));
    }
}
