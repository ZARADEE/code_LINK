package com.codelink.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.text.InputType
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Renders MCP primitive schemas without requiring users to write JSON. */
internal object FormDialog {
    fun interface Submit {
        fun send(response: JSONObject)
    }

    @JvmStatic
    fun show(activity: Activity, params: JSONObject, submit: Submit) {
        val panel =
            LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(28, 16, 28, 16)
            }
        panel.addView(
            TextView(activity).apply {
                text = params.optString("message")
                textSize = 16f
            }
        )
        val values = linkedMapOf<String, () -> Any?>()
        val schema = params.optJSONObject("requestedSchema")
        val url = params.optString("mode") == "url"
        if (url) {
            val address = params.optString("url")
            panel.addView(
                TextView(activity).apply {
                    text = address
                    setTextIsSelectable(true)
                }
            )
            panel.addView(
                Button(activity).apply {
                    text = "在浏览器中打开"
                    setOnClickListener {
                        try {
                            val uri = Uri.parse(address)
                            if (uri.scheme != "https") throw Exception("仅支持 HTTPS 地址，请在电脑处理此请求")
                            activity.startActivity(Intent(Intent.ACTION_VIEW, uri))
                        } catch (error: Exception) {
                            Toast.makeText(activity, error.message, Toast.LENGTH_LONG).show()
                        }
                    }
                }
            )
        } else {
            val properties = schema?.optJSONObject("properties")
            if (properties == null) {
                AlertDialog.Builder(activity)
                    .setTitle("工具交互")
                    .setMessage("此表单格式暂未支持，请在电脑命令行处理。")
                    .setNegativeButton("关闭", null)
                    .show()
                return
            }
            val required = hashSetOf<String>()
            val keys = schema.optJSONArray("required")
            if (keys != null)
                for (index in 0 until keys.length()) required.add(keys.optString(index))
            val iterator = properties.keys()
            while (iterator.hasNext()) {
                val key = iterator.next()
                val field = properties.optJSONObject(key) ?: continue
                val title = field.optString("title", key)
                val type = field.optString("type", "string")
                panel.addView(
                    TextView(activity).apply {
                        text = title + if (key in required) " *" else ""
                        textSize = 15f
                        setPadding(0, 18, 0, 4)
                    }
                )
                if (field.optString("description").isNotEmpty()) {
                    panel.addView(
                        TextView(activity).apply { text = field.optString("description") }
                    )
                }
                if (type == "boolean") {
                    val box =
                        CheckBox(activity).apply {
                            text = title
                            isChecked = field.optBoolean("default", false)
                            contentDescription = "form-" + key
                        }
                    panel.addView(box)
                    values[key] = { box.isChecked }
                    continue
                }
                val options = field.optJSONArray("enum")
                val oneOf = field.optJSONArray("oneOf")
                val names = field.optJSONArray("enumNames")
                if (options != null || oneOf != null) {
                    val choices = arrayListOf<Any?>(null)
                    val labels = arrayListOf("请选择")
                    val count = options?.length() ?: oneOf!!.length()
                    for (index in 0 until count) {
                        val value =
                            if (options != null) options.opt(index)
                            else oneOf!!.optJSONObject(index).opt("const")
                        choices.add(value)
                        labels.add(
                            if (options != null) {
                                names?.optString(index, value.toString()) ?: value.toString()
                            } else oneOf!!.optJSONObject(index).optString("title", value.toString())
                        )
                    }
                    val spinner =
                        Spinner(activity).apply {
                            adapter =
                                ArrayAdapter(
                                    activity,
                                    android.R.layout.simple_spinner_dropdown_item,
                                    labels,
                                )
                            contentDescription = "form-" + key
                        }
                    panel.addView(spinner)
                    val default = field.opt("default")
                    if (default != null) spinner.setSelection(maxOf(0, choices.indexOf(default)))
                    values[key] = {
                        choices[spinner.selectedItemPosition].also {
                            if (it == null && key in required) throw Exception("请选择 " + title)
                        }
                    }
                    continue
                }
                if (type == "array") {
                    val items = field.optJSONObject("items")
                    val entries = items?.optJSONArray("enum")
                    val titled = items?.optJSONArray("anyOf")
                    if (entries != null || titled != null) {
                        val boxes = arrayListOf<CheckBox>()
                        val choices = arrayListOf<Any?>()
                        val count = entries?.length() ?: titled!!.length()
                        for (index in 0 until count) {
                            val value =
                                if (entries != null) entries.opt(index)
                                else titled!!.optJSONObject(index).opt("const")
                            val box =
                                CheckBox(activity).apply {
                                    text =
                                        if (entries != null) value.toString()
                                        else
                                            titled!!
                                                .optJSONObject(index)
                                                .optString("title", value.toString())
                                }
                            panel.addView(box)
                            boxes.add(box)
                            choices.add(value)
                        }
                        values[key] = {
                            val result = JSONArray()
                            for (index in boxes.indices) if (boxes[index].isChecked)
                                result.put(choices[index])
                            if (
                                result.length() <
                                    field.optInt("minItems", if (key in required) 1 else 0) ||
                                    result.length() > field.optInt("maxItems", Int.MAX_VALUE)
                            ) {
                                throw Exception("请检查 " + title + " 的选择数量")
                            }
                            result
                        }
                        continue
                    }
                }
                if (type !in listOf("string", "integer", "number")) {
                    AlertDialog.Builder(activity)
                        .setTitle("工具交互")
                        .setMessage("该工具包含暂未支持的表单字段，请在电脑命令行处理。")
                        .setNegativeButton("关闭", null)
                        .show()
                    return
                }
                val edit =
                    EditText(activity).apply {
                        setSingleLine(false)
                        contentDescription = "form-" + key
                        inputType =
                            if (type == "string")
                                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                            else
                                InputType.TYPE_CLASS_NUMBER or
                                    InputType.TYPE_NUMBER_FLAG_SIGNED or
                                    InputType.TYPE_NUMBER_FLAG_DECIMAL
                        if (field.has("default") && !field.isNull("default"))
                            setText(field.optString("default"))
                    }
                panel.addView(edit)
                values[key] = read@{
                    val text = edit.text.toString()
                    if (text.isEmpty()) {
                        if (key in required) throw Exception("请填写 " + title)
                        return@read null
                    }
                    if (type != "string") {
                        val number =
                            try {
                                text.toDouble()
                            } catch (_: Exception) {
                                throw Exception(title + " 需要填写数字")
                            }
                        if (
                            !number.isFinite() ||
                                number < field.optDouble("minimum", -Double.MAX_VALUE) ||
                                number > field.optDouble("maximum", Double.MAX_VALUE)
                        )
                            throw Exception(title + " 超出允许范围")
                        if (type == "integer") {
                            if (number != Math.rint(number)) throw Exception(title + " 需要填写整数")
                            return@read text.toLong()
                        }
                        return@read number
                    }
                    if (
                        text.length < field.optInt("minLength", 0) ||
                            text.length > field.optInt("maxLength", Int.MAX_VALUE)
                    ) {
                        throw Exception("请检查 " + title + " 的长度")
                    }
                    text
                }
            }
        }
        val scroll = ScrollView(activity).apply { addView(panel) }
        val dialog =
            AlertDialog.Builder(activity)
                .setTitle("工具需要你的确认")
                .setView(scroll)
                .setPositiveButton(if (url) "我已完成" else "提交", null)
                .setNegativeButton("拒绝") { _, _ -> respond(submit, "decline", null) }
                .setNeutralButton("稍后", null)
                .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                try {
                    val content = JSONObject()
                    for ((key, read) in values) read()?.let { content.put(key, it) }
                    respond(submit, "accept", if (url) null else content)
                    dialog.dismiss()
                } catch (error: Exception) {
                    Toast.makeText(activity, error.message, Toast.LENGTH_LONG).show()
                }
            }
        }
        dialog.show()
    }

    private fun respond(submit: Submit, action: String, content: JSONObject?) {
        try {
            submit.send(
                JSONObject().put("action", action).put("content", content ?: JSONObject.NULL)
            )
        } catch (error: JSONException) {
            throw IllegalStateException(error)
        }
    }
}
