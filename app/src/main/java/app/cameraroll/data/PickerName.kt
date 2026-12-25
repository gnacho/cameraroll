package app.cameraroll.data

/**
 * The system photo picker hides file names: it answers DISPLAY_NAME with "<id>.<ext>",
 * where the id is the photo's MediaStore _ID. With read access to the media library the
 * real name can be looked up by that id. These are the decisions, free of Android types.
 */
object PickerName {
    /** MediaStore id behind a photo picker URI, or null for any other kind of URI. */
    fun mediaStoreId(uri: String): Long? {
        if (!uri.startsWith("content://media/picker")) return null
        return uri.substringAfterLast('/').toLongOrNull()
    }

    /**
     * The MediaStore name, but only for the same file: a cloud item in the picker can carry
     * an id that means something else locally, so the sizes have to match.
     */
    fun choose(pickerName: String?, pickerSize: Long?, storeName: String?, storeSize: Long?): String? {
        if (storeName.isNullOrBlank() || pickerSize == null || storeSize == null) return pickerName
        return if (pickerSize == storeSize) storeName else pickerName
    }
}
