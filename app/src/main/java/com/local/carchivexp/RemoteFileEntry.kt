package com.local.carchivexp

import android.os.Parcel
import android.os.Parcelable

/**
 * Metadados de um arquivo trafegados entre o processo do app e o processo
 * privilegiado do Shizuku. Também usado como modelo de domínio pela UI.
 */
data class RemoteFileEntry(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val size: Long,
    val lastModified: Long,
    val permissions: String,
    val childCount: Int,
) : Parcelable {

    private constructor(p: Parcel) : this(
        name = p.readString().orEmpty(),
        path = p.readString().orEmpty(),
        isDirectory = p.readInt() != 0,
        size = p.readLong(),
        lastModified = p.readLong(),
        permissions = p.readString().orEmpty(),
        childCount = p.readInt(),
    )

    override fun writeToParcel(dest: Parcel, flags: Int) {
        dest.writeString(name)
        dest.writeString(path)
        dest.writeInt(if (isDirectory) 1 else 0)
        dest.writeLong(size)
        dest.writeLong(lastModified)
        dest.writeString(permissions)
        dest.writeInt(childCount)
    }

    override fun describeContents(): Int = 0

    companion object {
        @JvmField
        val CREATOR: Parcelable.Creator<RemoteFileEntry> = object : Parcelable.Creator<RemoteFileEntry> {
            override fun createFromParcel(source: Parcel): RemoteFileEntry = RemoteFileEntry(source)
            override fun newArray(size: Int): Array<RemoteFileEntry?> = arrayOfNulls(size)
        }
    }
}
