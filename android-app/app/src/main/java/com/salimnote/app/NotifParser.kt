package com.salimnote.app

import android.content.Context
import android.content.pm.PackageManager
import org.json.JSONObject
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 카드사·은행·페이 앱 알림에서 금액 / 가맹점 / 승인·취소 여부를 뽑아낸다.
 * 앱 이름은 알림을 보낸 패키지에서 찾고, 없으면 알림 제목을 쓴다.
 */
object NotifParser {

    /** 한국 카드사·은행·간편결제 앱 패키지 (알림이 오면 무조건 후보로 본다) */
    private val PACKAGES: Map<String, String> = mapOf(
        "com.shinhan.smartcaremgr" to "신한카드",
        "com.shinhan.sol" to "신한 SOL",
        "com.shinhan.sbanking" to "신한은행",
        "com.shinhancard.smartshinhan" to "신한카드",
        "com.samsungcard.mobile" to "삼성카드",
        "com.samsung.android.spay" to "삼성월렛",
        "com.hyundaicard.appcard" to "현대카드",
        "com.hyundaicard.hdcard" to "현대카드",
        "com.kbcard.cxh.appcard" to "KB국민카드",
        "com.kbcard.kbkookmincard" to "KB국민카드",
        "com.kbstar.kbbank" to "KB국민은행",
        "com.kbstar.starpush" to "KB국민은행",
        "com.lottecard.lottecardapp" to "롯데카드",
        "com.lottecard.mobile" to "롯데카드",
        "com.hanacard.mobile" to "하나카드",
        "com.hanabank.ebk.channel.android.hananbank" to "하나은행",
        "com.hanabank.hanabank" to "하나은행",
        "com.wooricard.wcard" to "우리카드",
        "com.wooribank.smart.npib" to "우리은행",
        "com.nhcard.nhcard" to "NH카드",
        "com.nh.mobile" to "NH농협",
        "com.nonghyup.nhbank" to "NH농협은행",
        "com.bccard.gpc" to "BC카드",
        "com.bccard.paybooc" to "페이북",
        "com.kakaobank.channel" to "카카오뱅크",
        "com.kakaopay.app" to "카카오페이",

        "viva.republica.toss" to "토스",
        "com.naverfin.paynow" to "네이버페이",
        "com.kbank.app" to "케이뱅크",
        "com.ibk.android.ionebank" to "IBK기업은행",
        "com.epost.psf.smartbank" to "우체국뱅킹",
        "com.scbank.app" to "SC제일은행",
        "com.payco.welcome" to "페이코",
        "com.money.meritz" to "메리츠증권"
    )

    private val FIN_WORDS = listOf("승인", "결제", "출금", "입금", "취소", "이체")

    private val AMOUNT_RE = Regex("""([0-9][0-9,]*(?:\.[0-9]+)?)\s*원""")
    private val CARD_NO_RE = Regex("""\d{4}[-\s]?\d{2,4}[-\s]?\d{2,4}[-\s]?\d{4}""")
    private val MASK_RE = Regex("""\*{4}[-\s]?\*{4}""")
    private val DATE_RE = Regex("""\d{1,4}\s*[./-]\s*\d{1,2}\s*[./-]?\s*\d{0,2}""")
    private val TIME_RE = Regex("""\d{1,2}:\d{2}(:\d{2})?""")
    private val NOISE_RE = Regex(
        """(승인취소|승인|결제취소|취소|출금|입금|이체|자동이체|체크|신용|일시불|할부|결제|완료|정상처리|정상|금액|잔액|누적|한도|포인트|적립|사용|처리)"""
    )

    fun labelOf(pkg: String, ctx: Context?): String {
        PACKAGES[pkg]?.let { return it }
        if (ctx != null) {
            try {
                val pm = ctx.packageManager
                val appInfo = pm.getApplicationInfo(pkg, 0)
                val nm = pm.getApplicationLabel(appInfo).toString()
                if (!nm.isNullOrBlank()) return nm
            } catch (e: PackageManager.NameNotFoundException) {
                // ignore
            } catch (e: Exception) {
                // ignore
            }
        }
        return "알림"
    }

    fun isFinancial(pkg: String, text: String): Boolean {
        if (PACKAGES.containsKey(pkg)) return true
        if (!text.contains("원")) return false
        val lowered = text
        return FIN_WORDS.any { lowered.contains(it) }
    }

    fun nowStamp(): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.KOREA).format(Date())

    fun parse(ctx: Context?, pkg: String, title: String, body: String, postTime: Long): JSONObject? {
        val combined = listOf(title, body).filter { it.isNotBlank() }.joinToString(" ")
        if (combined.isBlank()) return null
        if (!isFinancial(pkg, combined)) return null

        val amountMatch = AMOUNT_RE.find(combined) ?: return null
        val amount = amountMatch.groupValues[1].replace(",", "").toDoubleOrNull()?.toLong() ?: return null
        if (amount <= 0L) return null

        val cancel = combined.contains("취소")
        val deposit = combined.contains("입금") && !combined.contains("출금")
        val type = if (cancel || deposit) "income" else "expense"

        val brand = labelOf(pkg, ctx)
        val merchant = merchantOf(combined, amountMatch.value, title)
        val key = hashOf("$pkg|$title|$body|$postTime")
        val stamp = SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.KOREA).format(Date(postTime))

        return JSONObject().apply {
            put("key", key)
            put("pkg", pkg)
            put("appLabel", brand)
            put("brand", brand)
            put("title", title.take(80))
            put("body", body.take(200))
            put("amount", amount)
            put("merchant", merchant)
            put("type", type)
            put("cancel", cancel)
            put("postedAt", stamp)
        }
    }

    private fun merchantOf(combined: String, amountToken: String, title: String): String {
        var t = combined
        t = t.replace(amountToken, " ")
        t = CARD_NO_RE.replace(t, " ")
        t = MASK_RE.replace(t, " ")
        t = DATE_RE.replace(t, " ")
        t = TIME_RE.replace(t, " ")
        t = t.replace(Regex("""\[[^\]]*\]"""), " ")
        t = t.replace(Regex("""\([^)]*\)"""), " ")
        t = NOISE_RE.replace(t, " ")
        t = t.replace(Regex("""[0-9,]+\s*원"""), " ")
        t = t.replace(Regex("""\s+"""), " ").trim()
        t = t.trim(' ', '-', ':', '·', '|', ',')
        if (t.isBlank()) t = title.replace(NOISE_RE, " ").replace(Regex("""\s+"""), " ").trim()
        return t.take(40)
    }

    private fun hashOf(s: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        val d = md.digest(s.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder()
        for (b in d) sb.append(String.format("%02x", b))
        return sb.substring(0, 20)
    }
}
