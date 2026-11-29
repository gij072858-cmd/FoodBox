package com.gij072858.foodbox.core.data.mapper

import com.gij072858.foodbox.core.data.ColumnJson
import com.gij072858.foodbox.core.data.FoodBoxJson
import com.gij072858.foodbox.core.data.db.entity.ItemEntity
import com.gij072858.foodbox.core.domain.GranularLevel
import com.gij072858.foodbox.core.domain.Item
import com.gij072858.foodbox.core.domain.ItemKind
import com.gij072858.foodbox.core.domain.QuantityMode
import com.gij072858.foodbox.core.domain.StorageLocation
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer

// 对照 FoodBox-Go internal/data/sqlite/items.go 的读写列；空串写成 NULL，与 nullString 一致

internal fun ItemEntity.toDomain(): Item = Item(
    id = id,
    name = name,
    category = category,
    kind = ItemKind.of(kind),
    quantityMode = QuantityMode.of(quantityMode),
    quantity = quantity,
    unit = unit.orEmpty(),
    granularLevel = GranularLevel.of(granularLevel),
    storedAt = storedAt,
    shelfLifeDays = shelfLifeDays,
    expireAt = expireAt,
    storageLocation = StorageLocation.of(storageLocation),
    opened = opened,
    barcode = barcode.orEmpty(),
    imagePath = imagePath.orEmpty(),
    introWhat = introWhat.orEmpty(),
    introHow = introHow.orEmpty(),
    introStore = introStore.orEmpty(),
    introTip = introTip.orEmpty(),
    isCustom = isCustom,
    isDepleted = isDepleted,
    note = note.orEmpty(),
    createdAt = createdAt,
    updatedAt = updatedAt,
)

/** createdAt 为 0 时取 now，即新建行 */
internal fun Item.toEntity(now: Long): ItemEntity = ItemEntity(
    id = id,
    name = name,
    category = category,
    kind = kind.wire,
    quantityMode = quantityMode.wire,
    quantity = quantity,
    unit = unit.ifEmpty { null },
    granularLevel = granularLevel.wire.ifEmpty { null },
    storedAt = storedAt,
    shelfLifeDays = shelfLifeDays,
    expireAt = expireAt,
    storageLocation = storageLocation.wire,
    opened = opened,
    barcode = barcode.ifEmpty { null },
    imagePath = imagePath.ifEmpty { null },
    introWhat = introWhat.ifEmpty { null },
    introHow = introHow.ifEmpty { null },
    introStore = introStore.ifEmpty { null },
    introTip = introTip.ifEmpty { null },
    isCustom = isCustom,
    isDepleted = isDepleted,
    note = note.ifEmpty { null },
    createdAt = if (createdAt == 0L) now else createdAt,
    updatedAt = now,
)

private val longList = ListSerializer(Long.serializer())

internal fun decodeIds(raw: String): List<Long> =
    runCatching { FoodBoxJson.decodeFromString(longList, raw) }.getOrDefault(emptyList())

internal fun encodeIds(ids: List<Long>): String = ColumnJson.encodeToString(longList, ids)
