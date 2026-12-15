package vn.dang.chargemonitor.data

import android.content.Context

/** Các cài đặt nhỏ lưu trong SharedPreferences. */
class Prefs(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** "uA" hoặc "mA": đơn vị máy dùng để báo dòng điện, tự nhận ra ở lần sạc đầu. */
    var currentUnit: String?
        get() = sp.getString("current_unit", null)
        set(v) = sp.edit().putString("current_unit", v).apply()

    /** Dung lượng thiết kế (mAh) do người dùng nhập; 0 = chưa nhập. */
    var designMahUser: Int
        get() = sp.getInt("design_mah", 0)
        set(v) = sp.edit().putInt("design_mah", v).apply()

    /** Có chạy dịch vụ kèm thông báo trong lúc sạc hay không. */
    var notifyEnabled: Boolean
        get() = sp.getBoolean("notify", true)
        set(v) = sp.edit().putBoolean("notify", v).apply()

    /** Hệ thống chặn mở dịch vụ nền đến thời điểm này (ms); khi đó app đo ngay trong tác vụ hệ thống. */
    var fgsBlockedUntil: Long
        get() = sp.getLong("fgs_blocked_until", 0L)
        set(v) = sp.edit().putLong("fgs_blocked_until", v).apply()

    /** Các lần ước tính dung lượng đầy (mAh), mới nhất ở cuối, giữ tối đa 10 lần. */
    var capacityEstimates: List<Float>
        get() = sp.getString("cap_est", "")!!
            .split(',').mapNotNull { it.toFloatOrNull() }
        set(v) = sp.edit().putString("cap_est", v.takeLast(10).joinToString(",")).apply()
}
