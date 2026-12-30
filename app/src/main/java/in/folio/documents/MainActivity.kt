package `in`.folio.documents

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.lifecycle.ViewModelProvider

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val vm=ViewModelProvider(this)[FolioViewModel::class.java]
        setContent { FolioTheme { FolioApp(vm) } }
    }
}
