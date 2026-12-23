package ru.smartcampus

import android.app.Application
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.HiltAndroidApp
import ru.smartcampus.feature.campus.MapEngine
import ru.smartcampus.feature.session.SessionViewModel
import ru.smartcampus.navigation.CampusNavigation

@HiltAndroidApp
class SmartCampusApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        MapEngine.prepare(this)
    }
}

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val session: SessionViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 31) {
            splashScreen.setOnExitAnimationListener { it.remove() }
        }
        enableEdgeToEdge()
        setContent { CampusNavigation(session) }
    }
}
