package com.example.frontorganizapp

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class HistoryItem(
    val imagePath: String,
    val responseText: String,
    val timestamp: Long
)

class HistoryRepository(private val context: Context) {

    private val fileName = "history.json"

    private fun getFile(): File {
        return File(context.filesDir, fileName)
    }

    fun saveItem(item: HistoryItem) {
        val file = getFile()
        val jsonArray = if (file.exists()) {
            JSONArray(file.readText())
        } else JSONArray()

        val json = JSONObject().apply {
            put("imagePath", item.imagePath)
            put("responseText", item.responseText)
            put("timestamp", item.timestamp)
        }

        jsonArray.put(json)
        file.writeText(jsonArray.toString())
    }

    fun getHistory(): List<HistoryItem> {
        val file = getFile()
        if (!file.exists()) return emptyList()

        val jsonArray = JSONArray(file.readText())
        val list = mutableListOf<HistoryItem>()

        for (i in 0 until jsonArray.length()) {
            val obj = jsonArray.getJSONObject(i)
            list.add(
                HistoryItem(
                    imagePath = obj.getString("imagePath"),
                    responseText = obj.getString("responseText"),
                    timestamp = obj.getLong("timestamp")
                )
            )
        }
        return list
    }

    fun deleteItem(timestamp: Long) {
        val file = getFile()
        if (!file.exists()) return

        val jsonArray = JSONArray(file.readText())
        val newArray = JSONArray()

        for (i in 0 until jsonArray.length()) {
            val obj = jsonArray.getJSONObject(i)
            if (obj.getLong("timestamp") != timestamp) {
                newArray.put(obj)
            }
        }

        file.writeText(newArray.toString())
    }
}
