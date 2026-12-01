package com.example

import android.app.Application
import com.example.data.FirebaseProvider

class KaamConnectApplication : Application() {
  override fun onCreate() {
    super.onCreate()
    FirebaseProvider.getOrInitApp(this)
  }
}
