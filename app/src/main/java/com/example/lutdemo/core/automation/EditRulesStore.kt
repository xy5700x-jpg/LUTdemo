package com.example.lutdemo.core.automation

import android.content.Context
import java.io.File

/** 自动化规则的本机存储（files/rules.json，不随预设导出） */
object EditRulesStore {
    fun file(context: Context): File = File(context.filesDir, "rules.json")

    fun load(context: Context): List<EditRule> {
        val f = file(context)
        if (!f.isFile) {
            val defaults = EditRules.defaults()
            save(context, defaults)
            return defaults
        }
        return runCatching { EditRules.decode(f.readText()) }.getOrDefault(emptyList())
    }

    fun save(context: Context, rules: List<EditRule>) {
        runCatching { file(context).writeText(EditRules.encode(rules)) }
    }
}
