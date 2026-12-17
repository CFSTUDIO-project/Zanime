package app.zanime

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.zanime.ui.LocalGraph
import app.zanime.ui.root.RootScreen
import app.zanime.ui.root.RootViewModel
import app.zanime.ui.theme.ZanimeTheme

class MainActivity : ComponentActivity() {
    private val graph: AppGraph get() = (application as ZanimeApp).graph

    private val root: RootViewModel by viewModels {
        viewModelFactory { initializer { RootViewModel(graph) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // The app is always dark, so the system bars keep light icons.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        // A recreated activity has already handled the link that started it.
        if (savedInstanceState == null) root.handleLink(intent?.data)
        setContent {
            ZanimeTheme {
                CompositionLocalProvider(LocalGraph provides graph) {
                    RootScreen(root)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        root.handleLink(intent.data)
    }

    override fun onResume() {
        super.onResume()
        root.onResume()
    }
}
