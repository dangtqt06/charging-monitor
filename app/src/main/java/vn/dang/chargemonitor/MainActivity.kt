package vn.dang.chargemonitor

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import vn.dang.chargemonitor.data.Prefs
import vn.dang.chargemonitor.data.SessionStore
import vn.dang.chargemonitor.service.ChargeScheduler
import vn.dang.chargemonitor.service.ChargeService
import vn.dang.chargemonitor.ui.AppTheme
import vn.dang.chargemonitor.ui.ChargeScreen

class MainActivity : ComponentActivity() {

    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        if (Build.VERSION.SDK_INT >= 33 && Prefs(this).notifyEnabled &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        setContent { AppTheme { ChargeScreen() } }
    }

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch {
            val st = withContext(Dispatchers.Default) { SessionStore.tick(this@MainActivity) }
            // Đang sạc và bật thông báo: mở dịch vụ để ghi tiếp khi tắt màn hình.
            if (st.charging && Prefs(this@MainActivity).notifyEnabled && !ChargeService.running) {
                ChargeService.start(this@MainActivity)
            }
            // Hẹn Android gọi app ở lần cắm sạc tới (hoặc ngay bây giờ nếu đang sạc).
            ChargeScheduler.schedule(this@MainActivity)
        }
    }
}
