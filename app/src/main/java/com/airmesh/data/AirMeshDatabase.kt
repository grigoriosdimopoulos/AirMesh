package com.airmesh.data

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        PhoneEntity::class,
        ChatEntity::class,
        MessageEntity::class,
        PacketEntity::class,
        AnnounceEntity::class,
        SeenEntity::class,
        SettledEntity::class,
        DayEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class AirMeshDatabase : RoomDatabase() {
    abstract fun chats(): ChatDao
    abstract fun messages(): MessageDao
    abstract fun phones(): PhoneDao
    abstract fun packets(): PacketDao
    abstract fun days(): DayDao
}
