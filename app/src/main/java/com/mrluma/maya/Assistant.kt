package com.mrluma.maya

import com.mrluma.maya.data.*
import com.mrluma.maya.tools.CommandRouter
import kotlinx.coroutines.flow.first

/** Shared brain used by the chat screen, the voice screens and the floating assistant. */
class Assistant(private val app: MayaApp) {
    private val dao get() = app.db.dao()

    suspend fun cfg(): AiClient.Cfg {
        val p = app.settings.flow.first()
        val provider = p.g("provider", "gemini")
        val defModel = when (provider) { "gemini" -> "gemini-2.0-flash"; "openrouter" -> "meta-llama/llama-3.3-70b-instruct:free"; else -> "" }
        return AiClient.Cfg(provider, app.secure.get(provider), p.g("model_$provider", defModel), p.g("base_custom", ""))
    }

    private suspend fun systemPrompt(voice: Boolean): String {
        val p = app.settings.flow.first()
        val mem = if (p.gb("memory_on", true)) dao.memoriesOnce().take(30).joinToString("\n") { "- " + it.text } else ""
        val lang = when (p.g("lang", "bn")) { "bn" -> "Bengali"; "hi" -> "Hindi"; else -> "English" }
        return buildString {
            append("You are ${p.g("ai_name", "MAYA")}, a warm, friendly female AI assistant. Owner: ${p.g("owner", "Sohan")}. ")
            append("You were built by Sohan of Mr Luma. Reply in the language the user writes in (Bengali, English or Hindi); default $lang. ")
            append("Never ask for or repeat passwords, OTPs or PINs. ")
            if (voice) append("This is a spoken conversation: answer in 1-3 short sentences, plain text, no markdown. ")
            else append("Use Markdown (code in fenced blocks) when helpful. ")
            if (mem.isNotBlank()) append("\nThings you remember about the user:\n$mem")
        }
    }

    suspend fun voiceChatId(): Long = dao.chatByTitle("Voice conversation")?.id ?: dao.insertChat(Chat(title = "Voice conversation"))

    /** Stores the user message, runs a local phone command if it is one, otherwise asks the AI. */
    suspend fun respond(chatId: Long, text: String, voice: Boolean = false, imageB64: String? = null): String {
        dao.addMsg(Msg(chatId = chatId, role = "user", text = text))
        val chat = dao.chat(chatId)
        if (chat != null && chat.title == "New chat") dao.updateChat(chat.copy(title = text.take(32), updated = System.currentTimeMillis()))
        else if (chat != null) dao.updateChat(chat.copy(updated = System.currentTimeMillis()))

        val local = if (imageB64 == null) CommandRouter.tryHandle(app, text) else null
        val reply = if (local != null) local else {
            val turns = dao.msgsOnce(chatId).takeLast(20).map { AiClient.Turn(if (it.role == "user") "user" else "assistant", it.text) }
            val c = cfg()
            val res = app.ai.chat(c, systemPrompt(voice), turns, imageB64)
            bumpUsage(text.length + (res.getOrNull()?.length ?: 0))
            res.getOrElse { "⚠ ${it.message}" }
        }
        dao.addMsg(Msg(chatId = chatId, role = "assistant", text = reply))
        return reply
    }

    /** One-off AI call that is not stored in chat history (dev tools, reply drafts, screen analysis). */
    suspend fun oneShot(system: String, user: String, imageB64: String? = null): Result<String> {
        val res = app.ai.chat(cfg(), system, listOf(AiClient.Turn("user", user)), imageB64)
        bumpUsage(user.length + (res.getOrNull()?.length ?: 0))
        return res
    }

    private suspend fun bumpUsage(chars: Int) {
        val p = app.settings.flow.first()
        app.settings.put("usage_requests", (p.gi("usage_requests", 0) + 1).toString())
        app.settings.put("usage_chars", (p.gi("usage_chars", 0) + chars).toString())
    }
}
