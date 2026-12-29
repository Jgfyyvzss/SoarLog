package io.github.jgfyyvzss.soarlog.core.backup

import io.github.jgfyyvzss.soarlog.core.Msg
import io.github.jgfyyvzss.soarlog.core.MsgKey
import io.github.jgfyyvzss.soarlog.core.Role
import io.github.jgfyyvzss.soarlog.core.msg
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

sealed interface DecodeResult {
    data class Ok(val file: BackupFile) : DecodeResult
    data class Refused(val message: Msg) : DecodeResult
}

/** Reads and writes the backup file with stable output, so an export, import and export round trip is identical. */
object BackupCodec {
    @OptIn(ExperimentalSerializationApi::class)
    private val writer = Json {
        prettyPrint = true
        prettyPrintIndent = "  "
        encodeDefaults = true
        explicitNulls = true
    }

    private val reader = Json { ignoreUnknownKeys = true }

    /**
     * Upgrades from each older zip format version to the next, applied in order; the .json versions before 3 are
     * refused with the way back through an older app. Version 4 only adds fields that default to empty (no airfield
     * codes), so 3 to 4 only sets the version. Version 5 likewise only adds the flight release height and the Record
     * release height setting, which a version 4 file cannot hold, so 4 to 5 only sets the version too. Version 6 adds
     * the P2 name, empty by default, and the role MUTUAL_PIC, whose opening balance 5 to 6 adds: without the row,
     * a balance entered after a Restore would have nowhere to go.
     */
    private val upgrades: Map<Int, (JsonObject) -> JsonObject> = mapOf(
        3 to { json -> JsonObject(json + ("format_version" to JsonPrimitive(4))) },
        4 to { json -> JsonObject(json + ("format_version" to JsonPrimitive(5))) },
        5 to { json -> JsonObject(json + ("format_version" to JsonPrimitive(6)) + ("opening_balances" to withMutualPic(json["opening_balances"]))) },
    )

    /**
     * The opening balances with a zero MUTUAL_PIC one, unless there is one already. It carries the oldest time, as the
     * seeded rows do, so a Merge never puts it over a balance the pilot entered. Anything but an array is passed on
     * for decoding to refuse.
     */
    private fun withMutualPic(balances: JsonElement?): JsonElement {
        val rows: List<JsonElement> = when (balances) {
            null -> emptyList()
            is JsonArray -> balances
            else -> return balances
        }
        val role = JsonPrimitive(Role.MUTUAL_PIC.name)
        if (rows.any { (it as? JsonObject)?.get("role") == role }) return JsonArray(rows)
        return JsonArray(rows + JsonObject(mapOf("role" to role, "updated_at" to JsonPrimitive(BackupTime.toIso(0)))))
    }

    /** Sorts every array by id (opening balances by role, club links by id), as the stable output requires. */
    fun sorted(file: BackupFile): BackupFile = file.copy(
        launchTypes = file.launchTypes.sortedBy { it.id },
        clubs = file.clubs.sortedBy { it.id },
        airfields = file.airfields.map { it.copy(clubIds = it.clubIds.sorted()) }.sortedBy { it.id },
        gliders = file.gliders.sortedBy { it.id },
        flights = file.flights.sortedBy { it.id },
        witnessSignoffs = file.witnessSignoffs.sortedBy { it.id },
        endorsements = file.endorsements.sortedBy { it.id },
        openingBalances = file.openingBalances.sortedBy { it.role },
        importBatches = file.importBatches.sortedBy { it.id },
    )

    fun encode(file: BackupFile): String = writer.encodeToString(BackupFile.serializer(), sorted(file)) + "\n"

    fun decode(text: String): DecodeResult {
        val root = runCatching { reader.parseToJsonElement(text).jsonObject }.getOrNull()
            ?: return DecodeResult.Refused(msg(MsgKey.BACKUP_NOT_JSON))
        val format = runCatching { root["format"]?.jsonPrimitive?.content }.getOrNull()
        if (format != BACKUP_FORMAT) return DecodeResult.Refused(msg(MsgKey.BACKUP_NOT_BACKUP))
        val version = runCatching { root["format_version"]?.jsonPrimitive?.intOrNull }.getOrNull()
            ?: return DecodeResult.Refused(msg(MsgKey.BACKUP_NO_VERSION))
        if (version > BACKUP_FORMAT_VERSION) return DecodeResult.Refused(msg(MsgKey.BACKUP_NEWER, version))
        if (version < 1) return DecodeResult.Refused(msg(MsgKey.BACKUP_UNKNOWN_VERSION, version))
        if (version < FIRST_ZIP_FORMAT_VERSION) return DecodeResult.Refused(msg(MsgKey.BACKUP_OLD_FORMAT, LAST_JSON_BACKUP_APP))

        var json = root
        for (v in version until BACKUP_FORMAT_VERSION) {
            val step = upgrades[v] ?: return DecodeResult.Refused(msg(MsgKey.BACKUP_NO_UPGRADE, v))
            json = step(json)
        }
        return runCatching { DecodeResult.Ok(reader.decodeFromJsonElement(BackupFile.serializer(), json)) }
            .getOrElse { DecodeResult.Refused(msg(MsgKey.BACKUP_DAMAGED, it.message?.take(200) ?: "")) }
    }

    /** The file with its export time cleared, for comparing two exports. */
    fun withoutExportTime(text: String): String {
        val root = reader.parseToJsonElement(text).jsonObject
        return JsonObject(root + ("exported_at" to reader.parseToJsonElement("\"\""))).toString()
    }
}
