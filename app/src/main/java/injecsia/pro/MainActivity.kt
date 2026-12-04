package injecsia.pro

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import injecsia.pro.core.designsystem.theme.InjecsiaProTheme
import injecsia.pro.navigation.InjecsiaAppShell

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            InjecsiaProTheme {
                InjecsiaAppShell()
            }
        }
    }
}
