package id.mychick.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import id.mychick.app.ui.MyChickRoot
import id.mychick.app.ui.MyChickTheme

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MyChickTheme {
                MyChickRoot(viewModel)
            }
        }
    }
}
