package az.glucose.speaker

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity

/** Köhnə ayarlar ekranı (səsli oxuma, hədlər, vahid, icazələr). */
class SettingsActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        title = "Səs və sensor ayarları"
        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(R.id.settings, SettingsFragment())
                .commit()
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }
}
