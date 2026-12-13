package com.bmindfull.app

import android.app.Application

class BMindfullApp : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}
