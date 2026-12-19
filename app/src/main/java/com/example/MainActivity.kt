package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import coil.Coil
import coil.ImageLoader
import coil.decode.VideoFrameDecoder
import com.example.camera.ShooterViewModel
import com.example.ui.screens.CameraScreen
import com.example.ui.screens.MediaLibraryScreen
import com.example.ui.screens.WebcamStudioScreen
import com.example.ui.theme.ShooterTheme

object ShooterRoutes {
    const val ROUTE_CAMERA = "camera"
    const val ROUTE_LIBRARY = "library"
    const val ROUTE_WEBCAM = "webcam"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Coil.setImageLoader {
            ImageLoader.Builder(applicationContext)
                .components {
                    add(VideoFrameDecoder.Factory())
                }
                .crossfade(true)
                .build()
        }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            ShooterTheme {
                val navController = rememberNavController()
                val shooterViewModel: ShooterViewModel = viewModel()

                NavHost(
                    navController = navController,
                    startDestination = ShooterRoutes.ROUTE_CAMERA,
                ) {
                    composable(ShooterRoutes.ROUTE_CAMERA) {
                        CameraScreen(
                            viewModel = shooterViewModel,
                            onOpenLibrary = { navController.navigate(ShooterRoutes.ROUTE_LIBRARY) },
                            onOpenWebcamStudio = { navController.navigate(ShooterRoutes.ROUTE_WEBCAM) },
                        )
                    }
                    composable(ShooterRoutes.ROUTE_LIBRARY) {
                        MediaLibraryScreen(
                            viewModel = shooterViewModel,
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(ShooterRoutes.ROUTE_WEBCAM) {
                        WebcamStudioScreen(
                            viewModel = shooterViewModel,
                            onBack = { navController.popBackStack() },
                        )
                    }
                }
            }
        }
    }
}
