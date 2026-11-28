package com.femi.gallery.domain.model

object WriteLimits {
    /**
     * Largest number of files in one system confirmation dialog. Kept conservative so each
     * MediaStore request stays well within Binder parcel limits and MediaProvider's SQL/grant
     * limits across Android versions; larger operations are run chunk by chunk.
     */
    const val BATCH_SIZE = 100
}
