package com.example.nostoragerestrict;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XC_MethodReplacement;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * 解锁 DocumentsUI 文件选择器对 Android/data、Android/obb、Android/sandbox 的限制。
 *
 * 生效范围（LSPosed 作用域需勾选）：
 *   - com.google.android.documentsui / com.android.documentsui
 *   - com.android.externalstorage
 *
 * 原理：
 *   1) DocumentsUI 进程：Shared.shouldRestrictStorageAccessFramework() 强制返回 false，
 *      使 State.restrictScopeStorage 为 false，从而“使用此文件夹”按钮可用、
 *      不再显示“无法使用此文件夹”横幅；同时 isBlockedFromTree() 强制返回 false。
 *   2) ExternalStorageProvider 进程：shouldHideDocument() 与
 *      shouldBlockDirectoryFromTree() 强制返回 false，使 Android/data 下的文件可见、
 *      且目录不再带 FLAG_DIR_BLOCKS_OPEN_DOCUMENT_TREE 标志。
 */
public class Main implements IXposedHookLoadPackage {

    private static final String TAG = "NoStorageRestrict";

    private static final String PKG_DOCS_GOOGLE = "com.google.android.documentsui";
    private static final String PKG_DOCS_AOSP = "com.android.documentsui";
    private static final String PKG_EXTERNAL_STORAGE = "com.android.externalstorage";

    @Override
    public void handleLoadPackage(final XC_LoadPackage.LoadPackageParam lpparam) {
        final String pkg = lpparam.packageName;
        if (PKG_DOCS_GOOGLE.equals(pkg) || PKG_DOCS_AOSP.equals(pkg)) {
            hookDocumentsUi(lpparam);
        } else if (PKG_EXTERNAL_STORAGE.equals(pkg)) {
            hookExternalStorageProvider(lpparam);
        }
    }

    private static void hookDocumentsUi(final XC_LoadPackage.LoadPackageParam lpparam) {
        final ClassLoader cl = lpparam.classLoader;
        XposedBridge.log(TAG + ": hooking DocumentsUI in " + lpparam.packageName);

        // 1. Shared.shouldRestrictStorageAccessFramework(Activity) -> false
        hookStaticBoolean(cl, "com.android.documentsui.base.Shared",
                "shouldRestrictStorageAccessFramework", "android.app.Activity");

        // 2. DocumentInfo.isBlockedFromTree() -> false
        hookNoArgBoolean(cl, "com.android.documentsui.base.DocumentInfo",
                "isBlockedFromTree");

        // 3. 双保险：includeState 之后把 State.restrictScopeStorage 置 false
        hookStateAfter(cl, "com.android.documentsui.BaseActivity", "includeState");
        hookStateAfter(cl, "com.android.documentsui.picker.PickActivity", "includeState");
    }

    private static void hookExternalStorageProvider(final XC_LoadPackage.LoadPackageParam lpparam) {
        final ClassLoader cl = lpparam.classLoader;
        XposedBridge.log(TAG + ": hooking ExternalStorageProvider in " + lpparam.packageName);

        final String cls = "com.android.externalstorage.ExternalStorageProvider";
        hookStringBoolean(cl, cls, "shouldHideDocument");
        hookStringBoolean(cl, cls, "shouldBlockDirectoryFromTree");
    }

    /** 静态方法，参数为某类型，返回 boolean：替换为 false。 */
    private static void hookStaticBoolean(final ClassLoader cl, final String className,
            final String methodName, final String paramType) {
        try {
            final Class<?> c = XposedHelpers.findClass(className, cl);
            XposedHelpers.findAndHookMethod(c, methodName, paramType, new XC_MethodReplacement() {
                @Override
                protected Object replaceHookedMethod(final MethodHookParam param) {
                    return Boolean.FALSE;
                }
            });
            XposedBridge.log(TAG + ": hooked " + className + "." + methodName + "(" + paramType + ")");
        } catch (final Throwable t) {
            XposedBridge.log(TAG + ": FAILED " + className + "." + methodName + ": " + t);
        }
    }

    /** 无参方法，返回 boolean：替换为 false。 */
    private static void hookNoArgBoolean(final ClassLoader cl, final String className,
            final String methodName) {
        try {
            final Class<?> c = XposedHelpers.findClass(className, cl);
            XposedHelpers.findAndHookMethod(c, methodName, new XC_MethodReplacement() {
                @Override
                protected Object replaceHookedMethod(final MethodHookParam param) {
                    return Boolean.FALSE;
                }
            });
            XposedBridge.log(TAG + ": hooked " + className + "." + methodName + "()");
        } catch (final Throwable t) {
            XposedBridge.log(TAG + ": FAILED " + className + "." + methodName + ": " + t);
        }
    }

    /** 单个 String 参数、返回 boolean 的方法：替换为 false。 */
    private static void hookStringBoolean(final ClassLoader cl, final String className,
            final String methodName) {
        try {
            final Class<?> c = XposedHelpers.findClass(className, cl);
            XposedHelpers.findAndHookMethod(c, methodName, String.class, new XC_MethodReplacement() {
                @Override
                protected Object replaceHookedMethod(final MethodHookParam param) {
                    return Boolean.FALSE;
                }
            });
            XposedBridge.log(TAG + ": hooked " + className + "." + methodName + "(String)");
        } catch (final Throwable t) {
            XposedBridge.log(TAG + ": FAILED " + className + "." + methodName + ": " + t);
        }
    }

    /** 在 includeState(State) 执行后把 restrictScopeStorage 字段置 false。 */
    private static void hookStateAfter(final ClassLoader cl, final String className,
            final String methodName) {
        try {
            final Class<?> c = XposedHelpers.findClass(className, cl);
            XposedHelpers.findAndHookMethod(c, methodName, "com.android.documentsui.base.State",
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(final MethodHookParam param) {
                            if (param.args == null || param.args.length == 0
                                    || param.args[0] == null) {
                                return;
                            }
                            try {
                                XposedHelpers.setBooleanField(
                                        param.args[0], "restrictScopeStorage", false);
                            } catch (final Throwable t) {
                                XposedBridge.log(TAG + ": set field failed: " + t);
                            }
                        }
                    });
            XposedBridge.log(TAG + ": hooked " + className + "." + methodName + "(State)");
        } catch (final Throwable t) {
            XposedBridge.log(TAG + ": FAILED " + className + "." + methodName + ": " + t);
        }
    }
}
