package me.kotwicha.nspotify.platform

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResult
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSession.PromptDelegate
import org.mozilla.geckoview.GeckoSession.PromptDelegate.AlertPrompt
import org.mozilla.geckoview.GeckoSession.PromptDelegate.BeforeUnloadPrompt
import org.mozilla.geckoview.GeckoSession.PromptDelegate.ButtonPrompt
import org.mozilla.geckoview.GeckoSession.PromptDelegate.ChoicePrompt
import org.mozilla.geckoview.GeckoSession.PromptDelegate.FilePrompt
import org.mozilla.geckoview.GeckoSession.PromptDelegate.PopupPrompt
import org.mozilla.geckoview.GeckoSession.PromptDelegate.PromptResponse

class Prompts(private val activity: ComponentActivity) : PromptDelegate {
    private var pendingFile: Pair<FilePrompt, GeckoResult<PromptResponse>>? = null
    private val picker = activity.registerForActivityResult(StartActivityForResult(), ::onFilePicked)

    override fun onAlertPrompt(session: GeckoSession, prompt: AlertPrompt): GeckoResult<PromptResponse> {
        val result = GeckoResult<PromptResponse>()
        AlertDialog.Builder(activity)
            .setTitle(prompt.title)
            .setMessage(prompt.message)
            .setPositiveButton(android.R.string.ok, null)
            .setOnDismissListener { result.complete(prompt.dismiss()) }
            .show()
        return result
    }

    override fun onButtonPrompt(session: GeckoSession, prompt: ButtonPrompt): GeckoResult<PromptResponse> {
        val result = GeckoResult<PromptResponse>()
        var response: PromptResponse? = null
        AlertDialog.Builder(activity)
            .setTitle(prompt.title)
            .setMessage(prompt.message)
            .setPositiveButton(android.R.string.ok) { _, _ -> response = prompt.confirm(ButtonPrompt.Type.POSITIVE) }
            .setNegativeButton(android.R.string.cancel) { _, _ -> response = prompt.confirm(ButtonPrompt.Type.NEGATIVE) }
            .setOnDismissListener { result.complete(response ?: prompt.dismiss()) }
            .show()
        return result
    }

    override fun onChoicePrompt(session: GeckoSession, prompt: ChoicePrompt): GeckoResult<PromptResponse> {
        val result = GeckoResult<PromptResponse>()
        var response: PromptResponse? = null
        val choices = flatten(prompt.choices)
        val labels = choices.map { it.label }.toTypedArray<CharSequence>()
        val builder = AlertDialog.Builder(activity).setTitle(prompt.message ?: prompt.title)
        if (prompt.type == ChoicePrompt.Type.MULTIPLE) {
            val checked = choices.map { it.selected }.toBooleanArray()
            builder
                .setMultiChoiceItems(labels, checked) { _, index, value -> checked[index] = value }
                .setPositiveButton(android.R.string.ok) { _, _ ->
                    response = prompt.confirm(choices.filterIndexed { index, _ -> checked[index] }.toTypedArray())
                }
                .setNegativeButton(android.R.string.cancel, null)
        } else {
            builder.setSingleChoiceItems(labels, choices.indexOfFirst { it.selected }) { dialog, index ->
                response = prompt.confirm(choices[index])
                dialog.dismiss()
            }
        }
        builder.setOnDismissListener { result.complete(response ?: prompt.dismiss()) }.show()
        return result
    }

    override fun onBeforeUnloadPrompt(session: GeckoSession, prompt: BeforeUnloadPrompt): GeckoResult<PromptResponse> =
        GeckoResult.fromValue(prompt.confirm(AllowOrDeny.ALLOW))

    override fun onPopupPrompt(session: GeckoSession, prompt: PopupPrompt): GeckoResult<PromptResponse> =
        GeckoResult.fromValue(prompt.confirm(AllowOrDeny.ALLOW))

    override fun onFilePrompt(session: GeckoSession, prompt: FilePrompt): GeckoResult<PromptResponse> {
        pendingFile?.let { (old, result) -> result.complete(old.dismiss()) }
        val result = GeckoResult<PromptResponse>()
        pendingFile = prompt to result
        val types = prompt.mimeTypes?.filter { '/' in it }.orEmpty()
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType(types.singleOrNull() ?: "*/*")
            .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, prompt.type == FilePrompt.Type.MULTIPLE)
        if (types.size > 1) intent.putExtra(Intent.EXTRA_MIME_TYPES, types.toTypedArray())
        picker.launch(intent)
        return result
    }

    private fun onFilePicked(picked: ActivityResult) {
        val (prompt, result) = pendingFile ?: return
        pendingFile = null
        val data = picked.data
        val clip = data?.clipData
        val uris = if (clip != null) {
            (0 until clip.itemCount).map { clip.getItemAt(it).uri }
        } else {
            listOfNotNull(data?.data)
        }
        result.complete(
            if (picked.resultCode != Activity.RESULT_OK || uris.isEmpty()) {
                prompt.dismiss()
            } else {
                prompt.confirm(activity, uris.toTypedArray())
            },
        )
    }

    private fun flatten(choices: Array<ChoicePrompt.Choice>): List<ChoicePrompt.Choice> =
        choices.flatMap { choice ->
            val items = choice.items
            when {
                items != null -> flatten(items)
                choice.separator || choice.disabled -> emptyList()
                else -> listOf(choice)
            }
        }
}
