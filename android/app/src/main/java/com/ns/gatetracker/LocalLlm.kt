package com.ns.gatetracker

import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.MessageCallback
import com.google.ai.edge.litertlm.OpenApiTool
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.tool
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Runs the offline model (Gemma, through LiteRT-LM). No Android code here, so the same file is tested on a computer.
 * Request:  {system, messages:[{role:"user"|"model", text}], tools:[{name, description, parameters}], maxTokens}
 * Answer:   the same shape as Gemini: {candidates:[{content:{parts:[{text} | {functionCall:{name,args}}]}}]}
 */
class LocalLlm(modelPath: String, gpu: Boolean, cacheDir: String) : AutoCloseable {
    private val engine = Engine(EngineConfig(modelPath = modelPath,
        backend = if (gpu) Backend.GPU() else Backend.CPU(), maxNumTokens = 8192, cacheDir = cacheDir))

    init { engine.initialize() }

    /** The app runs the tools itself (with Undo), so the model only names them. */
    private class Spec(private val json: String) : OpenApiTool {
        override fun getToolDescriptionJsonString() = json
        override fun execute(paramsJsonString: String) = "{}"
    }

    fun ask(req: JSONObject, onText: (String) -> Unit): JSONObject {
        val msgs = req.getJSONArray("messages")
        val history = (0 until msgs.length() - 1).map { k ->
            val m = msgs.getJSONObject(k)
            if (m.getString("role") == "user") Message.user(m.getString("text")) else Message.model(m.getString("text"))
        }
        val specs = req.optJSONArray("tools") ?: JSONArray()
        val config = ConversationConfig(
            systemInstruction = Contents.of(req.getString("system")),
            initialMessages = history,
            tools = (0 until specs.length()).map { tool(Spec(specs.getJSONObject(it).toString())) },
            samplerConfig = SamplerConfig(topK = 20, topP = 0.9, temperature = 0.2),
            automaticToolCalling = false,
            maxOutputToken = req.optInt("maxTokens", 500),
        )
        val text = StringBuilder()
        val calls = JSONArray()
        var error: Throwable? = null
        engine.createConversation(config).use { conv ->
            val done = CountDownLatch(1)
            var last = 0L
            @Suppress("DEPRECATION")
            conv.sendMessageAsync(Contents.of(msgs.getJSONObject(msgs.length() - 1).getString("text")), object : MessageCallback {
                override fun onMessage(message: Message) {
                    for (p in message.contents.contents) if (p is Content.Text) text.append(p.text)
                    for (t in message.toolCalls)
                        calls.put(JSONObject().put("functionCall", JSONObject().put("name", t.name).put("args", JSONObject(t.arguments))))
                    val now = System.currentTimeMillis()
                    if (now - last > 120) { last = now; onText(text.toString()) }
                }
                override fun onDone() { done.countDown() }
                override fun onError(throwable: Throwable) { error = throwable; done.countDown() }
            })
            if (!done.await(4, TimeUnit.MINUTES)) { conv.cancelProcess(); error = Exception("timed out") }
        }
        error?.let { throw it }
        val parts = JSONArray()
        if (text.isNotBlank()) parts.put(JSONObject().put("text", text.toString()))
        for (k in 0 until calls.length()) parts.put(calls.get(k))
        return JSONObject().put("candidates", JSONArray().put(JSONObject().put("content", JSONObject().put("parts", parts))))
    }

    override fun close() = engine.close()
}
