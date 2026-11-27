package app.quicksnippet

import android.app.Application
import app.quicksnippet.data.LibraryStore

class QuickSnippetApp : Application() {
    lateinit var store: LibraryStore
        private set

    override fun onCreate() {
        super.onCreate()
        store = LibraryStore(this)
    }
}
