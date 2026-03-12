package com.soarclient.libraries.browser;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

import com.soarclient.logger.SoarLogger;
import com.soarclient.utils.Multithreading;

public class JCefBrowser {

    private static final String MCEF_CLASS = "net.ccbluex.liquidbounce.mcef.MCEF";
    private static final boolean AVAILABLE = isClassPresent(MCEF_CLASS);

    private static Object browser;
    private static boolean unsupport;

    private JCefBrowser() {
    }

    public static boolean isAvailable() {
        return AVAILABLE;
    }

    public static boolean hasBrowser() {
        return browser != null;
    }

    public static void init() {
        if (!AVAILABLE) {
            return;
        }

        try {
            Object mcef = getMcefInstance();
            invokeBest(mcef, "initialize");

            if (browser == null) {
                browser = invokeBest(mcef, "createBrowser", "https://www.google.com", true, 60);
                if (browser != null) {
                    invokeBest(browser, "resize", 1280, 720);
                }
            }
        } catch (Throwable t) {
            SoarLogger.error("JCEF", "Failed to initialize browser: " + t.getMessage());
            browser = null;
        }
    }

    public static void close() {
        if (!AVAILABLE) {
            browser = null;
            return;
        }

        try {
            if (browser != null) {
                invokeBest(browser, "close");
                browser = null;
            }

            Object mcef = getMcefInstance();
            if (isInitialized()) {
                invokeBest(mcef, "shutdown");
            }

            if (isWindows()) {
                killWindowsHelperProcess("jcef_helper.exe");
            }
        } catch (Throwable t) {
            SoarLogger.error("JCEF", "Failed to close browser: " + t.getMessage());
        }
    }

    public static void download() {
        if (!AVAILABLE) {
            SoarLogger.warn("JCEF", "MCEF runtime not present. Web browser mod will stay inactive on this build.");
            return;
        }

        try {
            Object mcef = getMcefInstance();
            Object resourceManager = invokeBest(mcef, "newResourceManager");

            if (!asBoolean(invokeBest(resourceManager, "isSystemCompatible"))) {
                unsupport = true;
                SoarLogger.error("JCEF", "The computer does not support the browser");
                return;
            }

            if (asBoolean(invokeBest(resourceManager, "requiresDownload"))) {
                Multithreading.runAsync(() -> {
                    try {
                        invokeBest(resourceManager, "downloadJcef");
                    } catch (Throwable t) {
                        SoarLogger.error("JCEF", "Failed downloading browser runtime: " + t.getMessage());
                    }
                });
            }
        } catch (Throwable t) {
            SoarLogger.error("JCEF", "Failed browser pre-download: " + t.getMessage());
        }
    }

    public static boolean isInitialized() {
        if (!AVAILABLE) {
            return false;
        }

        try {
            return asBoolean(invokeBest(getMcefInstance(), "isInitialized"));
        } catch (Throwable t) {
            return false;
        }
    }

    public static void doMessageLoopWork() {
        if (!AVAILABLE || browser == null) {
            return;
        }

        try {
            Object app = invokeBest(getMcefInstance(), "getApp");
            Object handle = invokeBest(app, "getHandle");
            invokeBest(handle, "N_DoMessageLoopWork");
        } catch (Throwable t) {
            SoarLogger.error("JCEF", "Message loop failed: " + t.getMessage());
        }
    }

    public static int getTextureId() {
        if (!AVAILABLE || browser == null) {
            return 0;
        }

        try {
            Object renderer = invokeBest(browser, "getRenderer");
            Object id = invokeBest(renderer, "getTextureID");
            return id instanceof Number n ? n.intValue() : 0;
        } catch (Throwable t) {
            return 0;
        }
    }

    public static void sendMousePress(int x, int y, int button) {
        invokeBrowser("sendMousePress", x, y, button);
    }

    public static void sendMouseRelease(int x, int y, int button) {
        invokeBrowser("sendMouseRelease", x, y, button);
    }

    public static void sendMouseMove(int x, int y) {
        invokeBrowser("sendMouseMove", x, y);
    }

    public static void sendMouseWheel(int x, int y, double delta) {
        invokeBrowser("sendMouseWheel", x, y, delta);
    }

    public static void sendKeyPress(int keyCode, int scanCode, int modifiers) {
        invokeBrowser("sendKeyPress", keyCode, scanCode, modifiers);
    }

    public static void sendKeyRelease(int keyCode, int scanCode, int modifiers) {
        invokeBrowser("sendKeyRelease", keyCode, scanCode, modifiers);
    }

    public static void sendKeyTyped(char codePoint, int modifiers) {
        invokeBrowser("sendKeyTyped", codePoint, modifiers);
    }

    public static void setFocus(boolean focus) {
        invokeBrowser("setFocus", focus);
    }

    public static boolean isUnsupport() {
        return unsupport;
    }

    private static void invokeBrowser(String method, Object... args) {
        if (!AVAILABLE || browser == null) {
            return;
        }

        try {
            invokeBest(browser, method, args);
        } catch (Throwable ignored) {
        }
    }

    private static Object getMcefInstance() throws Exception {
        Class<?> mcefClass = Class.forName(MCEF_CLASS);
        Field instance = mcefClass.getField("INSTANCE");
        return instance.get(null);
    }

    private static Object invokeBest(Object target, String methodName, Object... args) throws Exception {
        Method best = null;
        Object[] bestArgs = null;

        for (Method method : target.getClass().getMethods()) {
            if (!method.getName().equals(methodName) || method.getParameterCount() != args.length) {
                continue;
            }

            Object[] converted = tryConvertArgs(method.getParameterTypes(), args);
            if (converted != null) {
                best = method;
                bestArgs = converted;
                break;
            }
        }

        if (best == null) {
            throw new NoSuchMethodException(methodName);
        }

        return best.invoke(target, bestArgs);
    }

    private static Object[] tryConvertArgs(Class<?>[] params, Object[] args) {
        Object[] converted = new Object[args.length];

        for (int i = 0; i < args.length; i++) {
            Object value = convertArg(params[i], args[i]);
            if (value == ConversionFail.INSTANCE) {
                return null;
            }
            converted[i] = value;
        }

        return converted;
    }

    private static Object convertArg(Class<?> targetType, Object arg) {
        if (arg == null) {
            return targetType.isPrimitive() ? ConversionFail.INSTANCE : null;
        }

        if (targetType.isInstance(arg)) {
            return arg;
        }

        if (targetType.isPrimitive()) {
            if (targetType == int.class && arg instanceof Number n) return n.intValue();
            if (targetType == long.class && arg instanceof Number n) return n.longValue();
            if (targetType == float.class && arg instanceof Number n) return n.floatValue();
            if (targetType == double.class && arg instanceof Number n) return n.doubleValue();
            if (targetType == short.class && arg instanceof Number n) return n.shortValue();
            if (targetType == byte.class && arg instanceof Number n) return n.byteValue();
            if (targetType == boolean.class && arg instanceof Boolean b) return b;
            if (targetType == char.class && arg instanceof Character c) return c;
            return ConversionFail.INSTANCE;
        }

        if (Number.class.isAssignableFrom(targetType) && arg instanceof Number) {
            Number n = (Number) arg;
            if (targetType == Integer.class) return n.intValue();
            if (targetType == Long.class) return n.longValue();
            if (targetType == Float.class) return n.floatValue();
            if (targetType == Double.class) return n.doubleValue();
            if (targetType == Short.class) return n.shortValue();
            if (targetType == Byte.class) return n.byteValue();
        }

        if (targetType == Boolean.class && arg instanceof Boolean) {
            return arg;
        }

        if (targetType == Character.class && arg instanceof Character) {
            return arg;
        }

        return ConversionFail.INSTANCE;
    }

    private static boolean asBoolean(Object value) {
        return value instanceof Boolean b && b;
    }

    private static boolean isClassPresent(String className) {
        try {
            Class.forName(className);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isWindows() {
        String os = System.getProperty("os.name", "").toLowerCase();
        return os.contains("win");
    }

    private static void killWindowsHelperProcess(String processName) {
        try {
            ProcessBuilder processBuilder = new ProcessBuilder("tasklist");
            Process process = processBuilder.start();

            BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()));
            String line;
            boolean isRunning = false;
            while ((line = reader.readLine()) != null) {
                if (line.contains(processName)) {
                    isRunning = true;
                    break;
                }
            }
            reader.close();

            if (isRunning) {
                ProcessBuilder killProcess = new ProcessBuilder("taskkill", "/F", "/IM", processName);
                killProcess.start();
            }
        } catch (IOException ignored) {
        }
    }

    private enum ConversionFail {
        INSTANCE
    }
}
