package com.example.letterly

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

sealed class Screen {
    data class Loading(val message: String) : Screen()
    data class Problem(val message: String) : Screen()
    data object Form : Screen()
    data class Matches(val query: Search, val page: Results, val hint: String? = null) : Screen()
}

class WordViewModel(app: Application, private val saved: SavedStateHandle) : AndroidViewModel(app) {
    val words = WordRepository(app)
    val library = Library(app)
    val installation = MutableStateFlow<Screen>(Screen.Loading("Opening dictionary…"))
    val ready get() = installation.value == Screen.Form
    val sections = Mode.entries.filter { it != Mode.SAVED } + Mode.SAVED
    val states = sections.associateWith { MutableStateFlow<Screen>(Screen.Form) }
    private val tasks = mutableMapOf<Mode, Job>()
    val scrollStates = mutableMapOf<Mode,android.os.Parcelable>()
    val revision = mutableMapOf<Mode,Int>()
    var mode: Mode
        get() = Mode.valueOf(saved.get<String>("mode") ?: Mode.PATTERN.name)
        set(value) { saved["mode"] = value.name }
    val screen get() = states.getValue(mode)
    var savedSection: Int
        get() = saved["section"] ?: 0
        set(value) { saved["section"] = value }
    var exportQuery: String?
        get() = saved["export"]
        set(value) { saved["export"] = value }

    init { install() }

    // Load the small immutable exercise files once per activity model, off the UI thread.
    internal val gameDeck = viewModelScope.async(Dispatchers.IO) {
        fun lines(name: String) = app.assets.open("$name-v1.txt").bufferedReader().use { it.readLines() }
        Deck(lines("practice"),lines("targets"),lines("sounds"))
    }

    fun install() {
        installation.value = Screen.Loading("Preparing the offline dictionary…")
        viewModelScope.launch {
            try {
                words.open { installation.value = Screen.Loading("Preparing the offline dictionary… $it%") }
                installation.value = Screen.Form
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                installation.value = Screen.Problem("Could not open the dictionary. Check free space and try again.")
            }
        }
    }

    fun draft(section: Mode) = saved.get<String>(section.name)?.let(::decode) ?: Search(section)
    fun remember(value: Search) { saved[value.mode.name] = value.encode() }
    fun split(section: Mode) = saved.get<Float>("split-$section") ?: 0.5f
    fun split(section: Mode, proportion: Float) { saved["split-$section"] = proportion }

    fun restore(section: Mode) {
        if (states.getValue(section).value == Screen.Form) {
            saved.get<String>("result-$section")?.let { search(decode(it), remember = false) }
        }
    }

    fun reset(section: Mode) {
        tasks.remove(section)?.cancel()
        saved.remove<String>("result-$section")
        remember(Search(section))
        scrollStates.remove(section)
        states.getValue(section).value = Screen.Form
    }

    fun replay(query: Search) {
        revision[query.mode] = (revision[query.mode] ?: 0) + 1
        search(query)
    }

    fun search(query: Search, remember: Boolean = true, live: Boolean = false) {
        val section = query.mode
        val state = states.getValue(section)
        tasks.remove(section)?.cancel()
        scrollStates.remove(section)
        this.remember(query)
        saved.remove<String>("result-$section")
        if (live && query.text.isBlank() && !query.filters.active) {
            state.value = Screen.Form
            return
        }
        tasks[section] = viewModelScope.launch {
            try {
                if (live) delay(if (section == Mode.DICTIONARY) 105 else 145)
                if (live && section == Mode.DICTIONARY) {
                    val names = words.suggestions(query.text, correct = false)
                    state.value = if (names.isEmpty()) Screen.Form else Screen.Matches(
                        query, Results(names, names.size, 0), "Suggestions")
                    return@launch
                }
                val plan = Matcher.compile(query)
                query.conflict()?.let { throw IllegalArgumentException(it) }
                val page = words.page(plan, 0, null, deferCount = true)
                if (section == Mode.DICTIONARY && page.total == 0) {
                    val names = words.suggestions(query.text, correct = true)
                    if (names.isNotEmpty()) {
                        state.value = Screen.Matches(query, Results(names,names.size,0), "No exact match. Did you mean…")
                        return@launch
                    }
                }
                saved["result-$section"] = query.encode()
                if (remember) library.record("history", query.encode())
                state.value = Screen.Matches(query,page)
                if (page.counting) {
                    // The existing adapter keeps its first window and scroll position.
                    val total = words.count(plan)
                    state.value = Screen.Matches(query,page.copy(total=total,counting=false))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                state.value = Screen.Problem(if (e is IllegalArgumentException) e.message.orEmpty()
                    else "This search could not finish. Please try again.")
            }
        }
    }

    override fun onCleared() { words.close() }
}
