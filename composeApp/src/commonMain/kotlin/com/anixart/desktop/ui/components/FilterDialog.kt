package com.anixart.desktop.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.anixart.desktop.data.model.FilterRequestBody
import com.anixart.desktop.ui.theme.AnixActiveIndicator
import com.anixart.desktop.ui.theme.AnixLavender
import com.anixart.desktop.ui.theme.AnixSurface
import com.anixart.desktop.ui.theme.AnixSurfaceElevated
import com.anixart.desktop.ui.theme.AnixTextSecondary

private val SORT_OPTIONS = listOf(0 to "По дате обновления", 1 to "По рейтингу", 2 to "По году выхода", 3 to "По популярности")
private val CATEGORY_OPTIONS = listOf<Pair<Long?, String>>(null to "Все", 1L to "Аниме", 2L to "Дунхуа")
private val STATUS_OPTIONS = listOf<Pair<Long?, String>>(null to "Все", 2L to "Онгоинг", 1L to "Завершён", 3L to "Анонс")
private val GENRES = listOf(
    "Экшен", "Приключения", "Комедия", "Драма", "Фэнтези", "Романтика", "Сёнэн", "Сёдзё", "Сэйнэн",
    "Фантастика", "Повседневность", "Триллер", "Психологическое", "Сверхъестественное", "Детектив",
    "Исекай", "Меха", "Спорт", "Музыка", "Школа", "Ужасы", "Мистика", "Гарем", "Военное"
)
private val EPISODE_OPTIONS = listOf<Triple<String, Int?, Int?>>(
    Triple("Любое", null, null), Triple("До 12", 0, 12), Triple("13–25", 13, 25), Triple("26–100", 26, 100), Triple("Больше 100", 100, null)
)
private val PROFILE_LISTS = listOf(1 to "Смотрю", 2 to "В планах", 3 to "Просмотрено", 4 to "Отложено", 5 to "Брошено")

fun FilterRequestBody.summary(): String {
    val parts = mutableListOf<String>()
    CATEGORY_OPTIONS.firstOrNull { it.first == categoryId && categoryId != null }?.let { parts += it.second }
    STATUS_OPTIONS.firstOrNull { it.first == statusId && statusId != null }?.let { parts += it.second }
    if (!genres.isNullOrEmpty()) parts += (if (genresExclude == true) "Кроме: " else "") + genres.joinToString(", ")
    when {
        startYear != null && endYear != null -> parts += "$startYear–$endYear"
        startYear != null -> parts += "с $startYear"
        endYear != null -> parts += "до $endYear"
    }
    EPISODE_OPTIONS.drop(1).firstOrNull { it.second == episodesFrom && it.third == episodesTo }?.let { parts += "${it.first} эп." }
    if (!profileListExclusions.isNullOrEmpty()) {
        parts += "Без: " + PROFILE_LISTS.filter { it.first in profileListExclusions }.joinToString(", ") { it.second.lowercase() }
    }
    SORT_OPTIONS.firstOrNull { it.first == (sort ?: 0) }?.let { parts += it.second.lowercase() }
    return parts.joinToString(" · ")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FilterDialog(
    initialFilter: FilterRequestBody,
    title: String = "Фильтры каталога",
    onDismiss: () -> Unit,
    onApply: (FilterRequestBody) -> Unit,
    onSetToMyTab: ((FilterRequestBody) -> Unit)? = null,
    myTabName: String = "Моя вкладка"
) {
    var sort by remember { mutableStateOf(initialFilter.sort ?: 0) }
    var category by remember { mutableStateOf(initialFilter.categoryId) }
    var status by remember { mutableStateOf(initialFilter.statusId) }
    var genres by remember { mutableStateOf(initialFilter.genres?.toSet() ?: emptySet()) }
    var genresExclude by remember { mutableStateOf(initialFilter.genresExclude == true) }
    var yearFrom by remember { mutableStateOf(initialFilter.startYear?.toString().orEmpty()) }
    var yearTo by remember { mutableStateOf(initialFilter.endYear?.toString().orEmpty()) }
    var episodes by remember {
        mutableStateOf(EPISODE_OPTIONS.indexOfFirst { it.second == initialFilter.episodesFrom && it.third == initialFilter.episodesTo }.coerceAtLeast(0))
    }
    var exclusions by remember { mutableStateOf(initialFilter.profileListExclusions?.toSet() ?: emptySet()) }

    fun build(): FilterRequestBody {
        val ep = EPISODE_OPTIONS[episodes]
        return initialFilter.copy(
            sort = sort,
            categoryId = category,
            statusId = status,
            genres = genres.takeIf { it.isNotEmpty() }?.toList(),
            genresExclude = genresExclude.takeIf { genres.isNotEmpty() },
            genresMode = if (genresExclude && genres.isNotEmpty()) 2 else null,
            startYear = yearFrom.toIntOrNull(),
            endYear = yearTo.toIntOrNull(),
            episodesFrom = ep.second,
            episodesTo = ep.third,
            profileListExclusions = exclusions.takeIf { it.isNotEmpty() }?.sorted()
        )
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(color = AnixSurface, shape = RoundedCornerShape(20.dp), modifier = Modifier.widthIn(min = 460.dp, max = 600.dp)) {
            Column(Modifier.padding(24.dp).verticalScroll(rememberScrollState())) {
                Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)

                FilterSection("Сортировка") {
                    SORT_OPTIONS.forEach { (code, label) -> FilterChipBox(label, sort == code) { sort = code } }
                }
                FilterSection("Категория") {
                    CATEGORY_OPTIONS.forEach { (id, label) -> FilterChipBox(label, category == id) { category = id } }
                }
                FilterSection("Статус") {
                    STATUS_OPTIONS.forEach { (id, label) -> FilterChipBox(label, status == id) { status = id } }
                }
                FilterSection("Жанры") {
                    GENRES.forEach { g -> FilterChipBox(g, g in genres) { genres = if (g in genres) genres - g else genres + g } }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                    Switch(
                        checked = genresExclude, onCheckedChange = { genresExclude = it },
                        colors = SwitchDefaults.colors(checkedTrackColor = AnixActiveIndicator, checkedThumbColor = AnixLavender)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("Исключить выбранные жанры", color = Color.White, fontSize = 13.sp)
                }
                FilterSection("Годы выхода") {
                    YearField("С", yearFrom) { yearFrom = it }
                    YearField("По", yearTo) { yearTo = it }
                }
                FilterSection("Количество эпизодов") {
                    EPISODE_OPTIONS.forEachIndexed { i, (label, _, _) -> FilterChipBox(label, episodes == i) { episodes = i } }
                }
                FilterSection("Исключить закладки") {
                    PROFILE_LISTS.forEach { (id, label) ->
                        FilterChipBox(label, id in exclusions) { exclusions = if (id in exclusions) exclusions - id else exclusions + id }
                    }
                }
                Text(
                    "Исключит из выдачи релизы из отмеченных списков закладок (нужен вход в аккаунт).",
                    color = AnixTextSecondary, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp)
                )

                Spacer(Modifier.height(24.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { onApply(FilterRequestBody()) }) { Text("Сбросить", color = AnixTextSecondary) }
                    if (onSetToMyTab != null) {
                        Spacer(Modifier.width(4.dp))
                        TextButton(onClick = { onSetToMyTab(build()) }) { Text("Установить для «$myTabName»", color = AnixLavender) }
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { onApply(build()) },
                        colors = ButtonDefaults.buttonColors(containerColor = AnixLavender),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("Применить", color = Color(0xFF121212), fontWeight = FontWeight.SemiBold) }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterSection(title: String, content: @Composable FlowRowScope.() -> Unit) {
    Spacer(Modifier.height(16.dp))
    Text(title, color = AnixTextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    Spacer(Modifier.height(8.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

@Composable
private fun FilterChipBox(label: String, active: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (active) AnixActiveIndicator else AnixSurfaceElevated)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) { Text(label, color = if (active) AnixLavender else Color.White, fontSize = 13.sp) }
}

@Composable
private fun YearField(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { v -> onChange(v.filter { it.isDigit() }.take(4)) },
        label = { Text(label) },
        singleLine = true,
        modifier = Modifier.width(110.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = AnixLavender, unfocusedBorderColor = AnixSurfaceElevated,
            focusedTextColor = Color.White, unfocusedTextColor = Color.White,
            focusedLabelColor = AnixLavender, unfocusedLabelColor = AnixTextSecondary, cursorColor = AnixLavender
        )
    )
}
