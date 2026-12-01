package com.example.data

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.firestoreSettings

object FirebaseProvider {
  private val options: FirebaseOptions by lazy {
    FirebaseOptions.Builder()
      .setApiKey("AIzaSyDcR-Ch_sWABCgieN_lbZ6ovjMrr476HIY")
      .setApplicationId("1:1044094197345:web:22f2e7f36ac6415f22d420")
      .setProjectId("kaam-connect-c4983")
      .setStorageBucket("kaam-connect-c4983.firebasestorage.app")
      .setGcmSenderId("1044094197345")
      .build()
  }

  @Volatile private var firestoreConfigured = false

  @Synchronized
  fun getOrInitApp(context: Context): FirebaseApp {
    val appContext = context.applicationContext
    val existingDefault =
      FirebaseApp.getApps(appContext).firstOrNull {
        it.name == FirebaseApp.DEFAULT_APP_NAME
      }
    return existingDefault ?: FirebaseApp.initializeApp(appContext, options)
  }

  @Synchronized
  fun getFirestore(context: Context): FirebaseFirestore {
    val db = FirebaseFirestore.getInstance(getOrInitApp(context))
    if (!firestoreConfigured) {
      runCatching {
        db.firestoreSettings = firestoreSettings {
          setLocalCacheSettings(PersistentCacheSettings.newBuilder().build())
        }
      }
      firestoreConfigured = true
    }
    return db
  }

  @Synchronized
  fun getAuth(context: Context): FirebaseAuth =
    FirebaseAuth.getInstance(getOrInitApp(context))
}
