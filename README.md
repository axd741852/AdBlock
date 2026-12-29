# 廣告封鎖（AdBlock）

免 Root 的 Android 廣告封鎖工具：本機 VPN DNS 封鎖 ＋ 內建廣告過濾瀏覽器（含 YouTube 網頁版處理）。

> 本專案與 Google、YouTube 無關，也不是 Google Play 的官方產品。
> YouTube 會持續修改播放器與廣告邏輯，去廣告效果可能需要跟著更新。

## 功能

| 功能 | 說明 |
|------|------|
| **本機 DNS 過濾** | `VpnService` 只把 DNS 查詢導進 App，命中封鎖名單回 NXDOMAIN，其餘轉上游 DNS；免 Root、其他流量不經過 VPN。 |
| **內建廣告瀏覽器** | WebView 瀏覽器：hosts 主機封鎖（約 8.5 萬網域）＋ EasyList 通用元素隱藏規則（約 1.3 萬條）＋ YouTube 網頁版處理（清除播放器廣告欄位、跳過廣告影片、隱藏反攔截提示）。 |
| **方案** | 網站廣告封鎖：首次開啟試用 20 天，1.5 USDT 一次買斷；YouTube 廣告封鎖：2.5 USDT 一次買斷。以 USDT（TRC20）付款，輸入交易 TXID 由 Tronscan API 驗證。 |

## 收費與試用（USDT）

| 功能 | 價格 | 試用 |
|------|------|------|
| 網站廣告封鎖（一般網頁、請求封鎖＋CSS 隱藏） | 1.5 USDT 一次買斷 | 首次開啟起 20 天 |
| YouTube 廣告封鎖（播放器廣告欄位清除、跳過廣告） | 2.5 USDT 一次買斷 | 無 |

- 錢包（TRC20）：`TDuML2o2rBnf7HLiZiG83jLj8yWKUkLSsc`
- 流程：解鎖視窗 → 選方案 → 顯示收款地址與金額 → 使用者轉 USDT（TRC20）→ 輸入 TXID → `UsdtVerifier` 透過 Tronscan API 驗證「已確認、成功、轉入此地址、金額足夠」→ 解鎖。
- 同一 TXID 只能使用一次（`Entitlements.isTxUsed`）。
- 狀態存在 `Entitlements`（SharedPreferences：`trial_start`、`web_unlocked`、`youtube_unlocked`、`tx_<txid>`）。
- 主頁「方案與解鎖」長按可重設 20 天試用（測試用）；瀏覽器上方的方案列點一下可打開解鎖視窗。
- 驗證靠公開 Tronscan API，沒有後端；API 限流時會提示稍後再試。開源 App 無法防止改 APK 繞過，這是已知限制。

## 截圖

（待補）

## 建置

需要 JDK 17、Android SDK（build-tools 內含 `aapt2`、`d8`、`apksigner`、`zipalign`，以及任一平台的 `android.jar`，專案以 `minSdk 29 / targetSdk 33` 建置）。

```bash
export ANDROID_SDK_ROOT=/path/to/android-sdk
export KS_PATH=$HOME/.android/debug.keystore         # 簽章用 keystore
export KS_ALIAS=androiddebugkey KS_PASS=android
./build.sh 1 1.0
# 產出 release/廣告封鎖.apk
```

- 在 ARM 主機（例如 Android 上的 proot Ubuntu）建置時，腳本會用 `qemu-x86_64-static` 執行 x86_64 的 `aapt2/zipalign`，可用 `QEMU` / `QEMU_LD_PREFIX` 覆寫。
- 產生過濾清單資產（`assets/ad_hosts.txt`、`assets/generic_adblock.js`）：

```bash
curl -sL -o /tmp/hosts.txt https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts
curl -sL -o /tmp/easylist.txt https://easylist.to/easylist/easylist.txt
python3 tools/build_assets.py
```

## 原始碼結構

| 檔案 | 作用 |
|------|------|
| `src/com/dsh/adblock/MainActivity.java` | 主畫面：DNS 防護、方案與解鎖、瀏覽器入口 |
| `src/com/dsh/adblock/AdBlockService.java` | `VpnService`：TUN、DNS 封包解析、轉上游 DNS |
| `src/com/dsh/adblock/Blocklist.java` | 內建廣告網域 + 自訂封鎖／允許（後綴比對，允許優先） |
| `src/com/dsh/adblock/BrowserActivity.java` | 內建瀏覽器、請求攔截、注入腳本、方案列 |
| `src/com/dsh/adblock/AdRules.java` | 瀏覽器請求封鎖規則（依解鎖狀態分開） |
| `src/com/dsh/adblock/AdHosts.java` | 載入 `assets/ad_hosts.txt` |
| `src/com/dsh/adblock/Entitlements.java` | 20 天試用與解鎖狀態（SharedPreferences） |
| `src/com/dsh/adblock/Paywall.java` | 解鎖方案 UI、USDT 付款流程 |
| `src/com/dsh/adblock/UsdtVerifier.java` | Tronscan API 驗證 TRC20 USDT 交易 |
| `assets/youtube_adblock.js` | YouTube 網頁注入腳本 |
| `assets/generic_adblock.js` | EasyList 通用元素隱藏 CSS |
| `assets/ad_hosts.txt` | 廣告主機清單（StevenBlack/hosts） |
| `tools/build_assets.py` | 重新產生過濾資產 |

## 隱私

- 沒有分析、追蹤或廣告 SDK。
- DNS 防護只改寫 DNS，不會把查詢上傳给本專案（查詢會轉到使用者選定的上游 DNS）。
- 沒有帳號系統；試用與解鎖狀態只存在裝置本機。

## 授權

GPL-3.0，見 [LICENSE](LICENSE)。
