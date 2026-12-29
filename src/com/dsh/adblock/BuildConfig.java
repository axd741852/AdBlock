package com.dsh.adblock;

/** 建置變體設定：全解鎖版由 build.sh 的 FULL=1 切換（編譯期常數）。 */
public class BuildConfig {
    /** true = 全解鎖版本（不顯示解鎖入口、所有功能視為已解鎖）。 */
    public static final boolean FULL_UNLOCKED = false;
}
