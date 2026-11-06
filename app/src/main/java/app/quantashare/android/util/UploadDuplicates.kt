package app.quantashare.android.util

import app.quantashare.android.data.SelectedFile

/** Names and sizes indicate a possible duplicate, never a verified content match. */
data class ExistingUpload(val name: String, val size: Long, val shareUrl: String? = null,
    val recordId: String? = null, val inSelection: Boolean = false)
data class UploadNameConflict(val name: String, val copyName: String, val selectedSize: Long,
    val existingSize: Long, val inSelection: Boolean)
data class UploadDuplicatePlan(val originals: List<SelectedFile>, val copies: List<SelectedFile>,
    val conflicts: List<UploadNameConflict>, val existing: List<ExistingUpload>)

object UploadDuplicates {
    fun plan(files: List<SelectedFile>, existing: List<ExistingUpload>): UploadDuplicatePlan {
        val known = existing.groupBy { FileRules.nameKey(it.name) }.mapValues { it.value.toMutableList() }.toMutableMap()
        // Reserve all selected names up front so a generated copy never steals a later original name.
        val occupied = (existing.map { FileRules.nameKey(it.name) } + files.map { FileRules.nameKey(it.name) }).toMutableSet()
        val originals = mutableListOf<SelectedFile>()
        val copies = mutableListOf<SelectedFile>()
        val conflicts = mutableListOf<UploadNameConflict>()
        val reused = mutableListOf<ExistingUpload>()
        files.forEach { selected ->
            val file = selected.copy(name = FileRules.name(selected.name))
            val key = FileRules.nameKey(file.name)
            val candidates = known[key].orEmpty()
            val match = candidates.firstOrNull { file.size >= 0 && it.size == file.size } ?: candidates.firstOrNull()
            if (match == null) {
                originals.add(file); copies.add(file)
                known.getOrPut(key) { mutableListOf() }.add(ExistingUpload(file.name, file.size, inSelection = true))
            } else {
                val copyName = FileRules.copyName(file.name, occupied)
                occupied.add(FileRules.nameKey(copyName))
                copies.add(file.copy(name = copyName))
                conflicts.add(UploadNameConflict(file.name, copyName, file.size, match.size, match.inSelection))
                reused.add(match)
            }
        }
        return UploadDuplicatePlan(originals, copies, conflicts, reused)
    }
}
