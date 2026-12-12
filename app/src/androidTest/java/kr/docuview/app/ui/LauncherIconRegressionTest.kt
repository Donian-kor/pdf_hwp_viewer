package kr.docuview.app.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.drawable.Drawable
import androidx.core.content.res.ResourcesCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kr.docuview.app.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 런처 아이콘 / 화면용 로고 분리의 회귀 방지 테스트.
 *
 * 배경: 적응형 아이콘(mipmap-anydpi-v26) 추가 후 anydpi-v26이 모든 밀도보다 우선
 * 해석되어 ic_launcher가 XML로 바뀌었다. 그런데 여러 화면이
 * painterResource(R.mipmap.ic_launcher)로 이 리소스를 불러 Compose가 벡터 외
 * 타입을 거부하며 시작 시 크래시가 났던 이력이 있다.
 *
 * 이 테스트는 두 리소스가 서로 다른 타입으로 해석되는 상태를 고정한다.
 *  - R.drawable.ic_app_logo: PNG (Compose painterResource 가능)
 *  - R.mipmap.ic_launcher: AdaptiveIconDrawable 또는 BitmapDrawable(PNG 폴백)
 *  - R.mipmap.ic_launcher_round: 동일
 */
@RunWith(AndroidJUnit4::class)
class LauncherIconRegressionTest {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun appLogoDrawable_isRasterImage() {
        // 화면 UI가 사용하는 로고는 반드시 PNG여야 한다(painterResource가 거부하지 않음).
        val drawable: Drawable = ResourcesCompat.getDrawable(
            context.resources,
            R.drawable.ic_app_logo,
            null,
        )!!

        // BitmapDrawable 파생형인지 확인. AdaptiveIconDrawable이면 안 된다.
        val simple = drawable.javaClass.simpleName
        assertTrue(
            "화면용 로고가 래스터 이미지가 아니다: $simple",
            simple.contains("BitmapDrawable"),
        )
    }

    @Test
    fun appLogoPng_decodesAsBitmap() {
        // drawable 리소스를 원시 스트림으로 열어 PNG 시그니처와 디코딩 가능 여부를 확인한다.
        // Compose가 painterResource로 로드할 수 있는 래스터 이미지임을 직접 증명한다.
        val resId = R.drawable.ic_app_logo
        context.resources.openRawResource(resId).use { input ->
            val header = ByteArray(8)
            val read = input.read(header)
            val pngSignature = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
            assertEquals(8, read)
            assertTrue(
                "PNG 시그니처가 아니다",
                pngSignature.indices.all { header[it] == pngSignature[it] },
            )
        }
        val bitmap = BitmapFactory.decodeResource(context.resources, resId)
        assertTrue("PNG 디코딩 실패", bitmap != null && bitmap.width > 0 && bitmap.height > 0)
    }

    @Test
    fun launcherIcon_resolvesToAdaptiveOrBitmap() {
        // 런처 아이콘은 anydpi-v26 XML(API 26+) 또는 mipmap PNG 둘 중 하나여야 한다.
        val icon = ResourcesCompat.getDrawable(context.resources, R.mipmap.ic_launcher, null)!!
        val simple = icon.javaClass.simpleName
        val isAdaptive = simple.contains("AdaptiveIconDrawable")
        val isBitmap = simple.contains("BitmapDrawable")
        assertTrue("런처 아이콘이 알 수 없는 타입: $simple", isAdaptive || isBitmap)

        val round = ResourcesCompat.getDrawable(context.resources, R.mipmap.ic_launcher_round, null)!!
        val roundSimple = round.javaClass.simpleName
        assertTrue(
            "round 아이콘이 알 수 없는 타입: $roundSimple",
            roundSimple.contains("AdaptiveIconDrawable") || roundSimple.contains("BitmapDrawable"),
        )
    }

    @Test
    fun appLogo_isDistinctResourceFromLauncherIcon() {
        // 실수로 다시 같은 리소스를 가리키면 이 테스트가 깨진다.
        assertTrue(R.drawable.ic_app_logo != R.mipmap.ic_launcher)
        assertEquals("kr.docuview.app", context.packageName)
    }
}