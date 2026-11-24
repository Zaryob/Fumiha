package io.github.zaryob.fumiha

internal class ReaderRefreshCadence {
    private var document: Any? = null
    private var page: String? = null
    private var interval = 0
    private var pageChanges = 0

    fun pageDisplayed(document: Any, page: String, every: Int): Boolean {
        if (interval != every) {
            interval = every
            resetCount()
        }
        if (this.document !== document) {
            this.document = document
            this.page = page
            resetCount()
            return false
        }
        if (this.page == page) return false
        this.page = page
        if (interval <= 0 || ++pageChanges < interval) return false
        resetCount()
        return true
    }

    fun resetCount() {
        pageChanges = 0
    }
}
