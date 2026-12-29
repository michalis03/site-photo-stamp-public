package app.sitephotostamp

import android.content.SharedPreferences
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

fun Project.toJson(): JSONObject = JSONObject()
    .put("id", id).put("name", name).put("note", note).put("nameInStamp", nameInStamp)
    .put("sections", JSONArray(sections.map { s ->
        JSONObject().put("id", s.id).put("name", s.name).put("values", JSONArray(s.values))
            .put("showName", s.showName).putOpt("picked", s.picked)
    }))

@Throws(JSONException::class)
fun projectFrom(json: JSONObject) = Project(
    id = json.getString("id"),
    name = json.getString("name"),
    note = json.optString("note"),
    nameInStamp = json.optBoolean("nameInStamp"),
    sections = json.getJSONArray("sections").let { list ->
        List(list.length()) { i ->
            val s = list.getJSONObject(i)
            val values = s.getJSONArray("values")
            Section(
                id = s.getString("id"),
                name = s.getString("name"),
                values = List(values.length()) { values.getString(it) },
                showName = s.optBoolean("showName"),
                picked = if (s.has("picked")) s.getString("picked") else null,
            )
        }
    },
)

class SitesStore(private val prefs: SharedPreferences) {
    /** Null means there is no project yet and setup is needed. */
    fun load(): Sites? {
        val saved = prefs.getString("sites", null) ?: return fromVersion1()
        if (saved.isEmpty()) return null // the last project was deleted
        return try {
            val json = JSONObject(saved)
            val list = json.getJSONArray("projects")
            Sites(List(list.length()) { projectFrom(list.getJSONObject(it)) }, json.getString("current"))
                .takeIf { it.projects.isNotEmpty() }
        } catch (_: JSONException) {
            prefs.edit { putString("sites_broken", saved) }
            fromVersion1()
        }
    }

    fun save(sites: Sites?) = prefs.edit {
        putString("sites", if (sites == null) "" else JSONObject()
            .put("current", sites.currentId)
            .put("projects", JSONArray(sites.projects.map { it.toJson() }))
            .toString())
    }

    /** Version 1.0 had one fixed list of levels and one of cores. */
    private fun fromVersion1(): Sites? {
        if (listOf("levels", "cores", "level", "core", "note").none { prefs.contains(it) }) return null
        val project = Project(
            id = "v1",
            name = "My site",
            note = prefs.getString("note", null).orEmpty(),
            sections = listOf(
                Section("level", "Level", prefs.getString("levels", null)?.lines() ?: rangeValues("L", 0, 50, 2), false, prefs.getString("level", null)),
                Section("core", "Core", prefs.getString("cores", null)?.lines() ?: listOf("A", "B"), true, prefs.getString("core", null)),
            ),
        )
        return Sites(listOf(project), project.id)
    }
}
