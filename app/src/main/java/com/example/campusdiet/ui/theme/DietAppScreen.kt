package com.example.campusdiet.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.campusdiet.data.FoodRepository
import com.example.campusdiet.model.DailySummary
import com.example.campusdiet.model.FoodNutritionInfo
import com.example.campusdiet.model.MealItem
import com.example.campusdiet.model.MealRecord
import com.example.campusdiet.model.MealType
import com.example.campusdiet.model.NutrientResult
import com.example.campusdiet.model.NutritionCalculator
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CampusDietApp(viewModel: DietViewModel = viewModel()) {
    val uiState by viewModel.uiState.collectAsState()
    var selectedTab by remember { mutableIntStateOf(0) }
    val snackbarHostState = remember { SnackbarHostState() }
    var showSavedBanner by remember { mutableStateOf(false) }

    LaunchedEffect(showSavedBanner) {
        if (showSavedBanner) {
            snackbarHostState.showSnackbar("식사 기록이 저장되었습니다!")
            showSavedBanner = false
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "학식 식단 매니저",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = FoodRepository.DATA_SOURCE_NOTICE,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                )
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.RestaurantMenu, contentDescription = "식사 보여주기") },
                    label = { Text("식사 기록") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.AddCircleOutline, contentDescription = "음식 입력하기") },
                    label = { Text("음식 입력") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.Analytics, contentDescription = "식사 분석하기") },
                    label = { Text("영양 분석") }
                )
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
            when (selectedTab) {
                0 -> MealHistoryScreen(
                    records = uiState.records,
                    dailySummaries = uiState.dailySummaries,
                    onRecordClick = { viewModel.openDetailDialog(it) }
                )
                1 -> FoodInputScreen(
                    uiState = uiState,
                    // 검색어·선택 음식·섭취량 입력값은 ViewModel의 mutableStateOf에서 직접 읽는다.
                    // (StateFlow를 거치지 않아야 한글 IME 조합이 끊기지 않음 - DietViewModel 주석 참고)
                    searchQuery = viewModel.searchQuery,
                    searchResults = viewModel.searchResults,
                    selectedFood = viewModel.selectedFood,
                    gramsInput = viewModel.gramsInput,
                    canAddItem = viewModel.canAddItem,
                    onDateChange = viewModel::updateDate,
                    onTimeChange = viewModel::updateTime,
                    onMealTypeChange = viewModel::updateMealType,
                    onSearchQueryChange = viewModel::updateSearchQuery,
                    onSelectFood = viewModel::selectFood,
                    onGramsChange = viewModel::updateGramsInput,
                    onAddItem = { viewModel.addSelectedItem() },
                    onRemoveItem = viewModel::removeItemAt,
                    onPhotoUriChange = viewModel::updatePhotoUri,
                    onSampleTagChange = viewModel::updateSamplePhotoTag,
                    onSaveClick = {
                        if (viewModel.saveMealRecord()) {
                            showSavedBanner = true
                            selectedTab = 0
                        }
                    }
                )
                2 -> MealAnalysisScreen(uiState = uiState)
            }

            uiState.selectedRecordForDetail?.let { record ->
                MealDetailDialog(
                    record = record,
                    onDismiss = { viewModel.dismissDetailDialog() }
                )
            }
        }
    }
}

/**
 * 1. 식사 보여주기 화면 (날짜별 요약 및 식사 목록)
 */
@Composable
fun MealHistoryScreen(
    records: List<MealRecord>,
    dailySummaries: List<DailySummary>,
    onRecordClick: (MealRecord) -> Unit
) {
    val dateFormatter = remember { DateTimeFormatter.ofPattern("yyyy-MM-dd (E)") }
    val timeFormatter = remember { DateTimeFormatter.ofPattern("HH:mm") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 16.dp)
    ) {
        item {
            Text(
                text = "날짜별 열량 및 끼니 수 요약",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                dailySummaries.forEach { summary ->
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer
                        ),
                        modifier = Modifier.width(175.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = summary.date.format(dateFormatter),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "${summary.totalCalories} kcal",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "총 ${summary.mealCount}끼 섭취",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "식사 기록 목록 (터치하여 상세 영양소 확인)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        items(records, key = { it.id }) { record ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("meal_item_${record.mainFoodName}")
                    .clickable { onRecordClick(record) },
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Row(
                    modifier = Modifier
                        .padding(12.dp)
                        .fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MealThumbnail(
                        photoUri = record.photoUri,
                        sampleTag = record.samplePhotoTag,
                        modifier = Modifier.size(68.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AssistChip(
                                onClick = { onRecordClick(record) },
                                label = { Text(record.mealType.label) },
                                modifier = Modifier.height(26.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${record.date} ${record.time.format(timeFormatter)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = record.mainFoodName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "반찬: ${record.sideDishes} · ${record.intakeGrams.toInt()}g",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = "${record.calories} kcal",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
fun MealThumbnail(
    photoUri: String?,
    sampleTag: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.tertiaryContainer),
        contentAlignment = Alignment.Center
    ) {
        if (!photoUri.isNullOrBlank()) {
            AsyncImage(
                model = photoUri,
                contentDescription = "음식 사진",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = when (sampleTag) {
                        "분식/간식" -> Icons.Default.LocalCafe
                        "덮밥/면류" -> Icons.Default.RamenDining
                        else -> Icons.Default.LunchDining
                    },
                    contentDescription = sampleTag,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer
                )
                Text(
                    text = sampleTag,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
            }
        }
    }
}

/**
 * 목록 아이템 터치 시 표시되는 상세 다이얼로그
 *
 * - 위쪽: 음식별 이름·섭취량·탄수화물·단백질·지방·열량·식약처 식품코드
 * - 아래쪽: 위 음식들을 더한 합계
 * 사용자가 "음식별 값을 더하면 합계가 된다"는 것을 눈으로 확인할 수 있게 하는 것이 목적이다.
 */
@Composable
fun MealDetailDialog(
    record: MealRecord,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "${record.mainFoodName} (${record.mealType.label})",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            // 음식이 많으면 다이얼로그 내용이 화면을 넘칠 수 있으므로 세로 스크롤을 허용한다.
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MealThumbnail(
                    photoUri = record.photoUri,
                    sampleTag = record.samplePhotoTag,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(130.dp)
                )
                Text("식사 일시: ${record.date} ${record.time}")

                // ── 음식별 상세: 각 음식의 g과 그에 따른 영양소를 한 블록씩 보여준다 ──
                Text(
                    text = "음식별 섭취 내역 (${record.items.size}개)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                record.items.forEachIndexed { index, item ->
                    DetailItemRow(
                        item = item,
                        modifier = Modifier.testTag("detail_item_$index")
                    )
                }

                // ── 합계: MealRecord.totals(= calculateMeal(items))를 그대로 표시 ──
                HorizontalDivider()
                Text(
                    text = "합계 (총 ${formatGrams(record.intakeGrams)}g)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "섭취 열량: ${record.calories} kcal",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("detail_total_calories")
                )
                Text("• 탄수화물: ${record.carbs} g")
                Text("• 단백질: ${record.protein} g")
                Text("• 지방: ${record.fat} g")
                Text(
                    text = FoodRepository.DATA_SOURCE_NOTICE,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("닫기")
            }
        }
    )
}

/**
 * 상세 다이얼로그의 음식 1개 블록.
 * 1행: 음식 이름 + 열량, 2행: 섭취량·탄수화물·단백질·지방, 3행: 식약처 식품코드
 * 값은 MealItem.nutrients(= calculateItem: 100g당 값 × g / 100)를 그대로 쓴다.
 */
@Composable
private fun DetailItemRow(item: MealItem, modifier: Modifier = Modifier) {
    val n = item.nutrients
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .padding(8.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = item.food.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "${n.calories} kcal",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        // 합계 영역의 "• 탄수화물: …"과 구분되도록 음식별 줄에는 콜론 없이 표시한다.
        Text(
            text = "${formatGrams(item.grams)}g · 탄수화물 ${n.carbs}g · 단백질 ${n.protein}g · 지방 ${n.fat}g",
            style = MaterialTheme.typography.bodySmall
        )
        if (item.food.foodCode.isNotBlank()) {
            Text(
                text = "식약처 식품코드 ${item.food.foodCode} (${item.food.servingBase} 기준)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * 섭취량 표시용 포맷: 210.0 → "210", 72.5 → "72.5"
 * 정수 g에 불필요한 ".0"이 붙지 않게 하면서, 소수 입력은 그대로 보여준다.
 */
private fun formatGrams(grams: Double): String =
    if (grams % 1.0 == 0.0) grams.toLong().toString() else grams.toString()

/**
 * 2. 음식 입력하기 화면
 *
 * 입력 흐름: 음식 검색 → 검색 결과(또는 자주 먹는 반찬 칩)에서 선택 → 섭취량(g) 입력 → "추가"
 *  - 주음식과 반찬을 구분하지 않고 모두 같은 방법으로 추가하며, 첫 번째로 추가한 음식이 대표 이름이 된다.
 *  - 실시간 미리보기는 추가한 음식들의 합계(uiState.livePreview)를 보여준다.
 *  - 음식이 1개 이상이고 모든 섭취량이 0보다 클 때만 저장 버튼이 활성화된다.
 *
 * 검색어·선택 음식·섭취량 입력값은 ViewModel의 mutableStateOf 값을 파라미터로 받는다.
 * (화면은 상태를 직접 갖지 않는 stateless 컴포저블로 두어 미리보기·테스트가 쉬운 구조를 유지)
 */
@Composable
fun FoodInputScreen(
    uiState: DietUiState,
    searchQuery: String,
    searchResults: List<FoodNutritionInfo>,
    selectedFood: FoodNutritionInfo?,
    gramsInput: String,
    canAddItem: Boolean,
    onDateChange: (LocalDate) -> Unit,
    onTimeChange: (LocalTime) -> Unit,
    onMealTypeChange: (MealType) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectFood: (FoodNutritionInfo) -> Unit,
    onGramsChange: (String) -> Unit,
    onAddItem: () -> Unit,
    onRemoveItem: (Int) -> Unit,
    onPhotoUriChange: (String?) -> Unit,
    onSampleTagChange: (String) -> Unit,
    onSaveClick: () -> Unit
) {
    val context = LocalContext.current
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onPhotoUriChange(uri.toString())
        }
    }

    // 자주 먹는 반찬 칩 목록. DB가 바뀌지 않으므로 remember로 한 번만 필터링한다.
    // 칩을 누르면 검색 결과를 누른 것과 똑같이 "선택"만 되고, g 입력 후 "추가"를 눌러야 목록에 들어간다.
    val commonSides = remember {
        FoodRepository.foodItems.filter {
            it.name in listOf("얼갈이배추김치", "콩나물무침", "어묵볶음", "달걀후라이", "쌀밥")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("live_nutrition_preview_card")
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                // 추가한 음식들의 합계 열량. UI 테스트가 값을 확인할 수 있도록 testTag를 달아 둔다.
                Text(
                    text = "실시간 영양소 미리보기 (${uiState.livePreview.calories} kcal)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("live_preview_title")
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    NutrientBadge("탄수화물", "${uiState.livePreview.carbs}g")
                    NutrientBadge("단백질", "${uiState.livePreview.protein}g")
                    NutrientBadge("지방", "${uiState.livePreview.fat}g")
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    DatePickerDialog(
                        context,
                        { _, year, month, day ->
                            onDateChange(LocalDate.of(year, month + 1, day))
                        },
                        uiState.dateInput.year,
                        uiState.dateInput.monthValue - 1,
                        uiState.dateInput.dayOfMonth
                    ).show()
                },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(uiState.dateInput.toString())
            }

            OutlinedButton(
                onClick = {
                    TimePickerDialog(
                        context,
                        { _, hour, minute ->
                            onTimeChange(LocalTime.of(hour, minute))
                        },
                        uiState.timeInput.hour,
                        uiState.timeInput.minute,
                        true
                    ).show()
                },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.AccessTime, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(uiState.timeInput.format(DateTimeFormatter.ofPattern("HH:mm")))
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MealType.entries.forEach { type ->
                FilterChip(
                    selected = uiState.mealTypeInput == type,
                    onClick = { onMealTypeChange(type) },
                    label = { Text(type.label) }
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MealThumbnail(
                photoUri = uiState.photoUriInput,
                sampleTag = uiState.samplePhotoTagInput,
                modifier = Modifier.size(64.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedButton(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                ) {
                    Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("갤러리 사진 선택")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("학식 정식", "덮밥/면류", "분식/간식").forEach { tag ->
                        SuggestionChip(
                            onClick = { onSampleTagChange(tag) },
                            label = { Text(tag, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
        }

        // ── ① 음식 검색창 ──
        // value/onValueChange가 ViewModel의 mutableStateOf(searchQuery)와 직접 연결되어 있어
        // 키 입력이 같은 프레임에 반영되므로 한글 조합(ㄱ+ㅏ → 가)이 깨지지 않는다.
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            label = { Text("음식 검색 (식약처 DB 100종)") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("input_food_search"),
            singleLine = true
        )

        // ── ② 검색 결과: 누르면 해당 음식이 "선택"된다 (아직 목록에 추가되지는 않음) ──
        // DB에 있는 음식만 결과로 나오므로, DB에 없는 음식은 애초에 추가할 방법이 없다.
        if (searchResults.isEmpty()) {
            Text(
                text = "검색 결과가 없습니다. 식약처 DB 100종에 있는 음식만 추가할 수 있어요.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                searchResults.forEach { food ->
                    FilterChip(
                        selected = selectedFood?.id == food.id,
                        onClick = { onSelectFood(food) },
                        label = { Text("${food.name} (${food.kcalPer100g.toInt()}kcal/${food.servingBase})") },
                        modifier = Modifier.testTag("search_result_${food.name}")
                    )
                }
            }
        }

        // ── 자주 먹는 반찬 칩: 검색 없이 빠르게 "선택"하는 단축 버튼 ──
        // 예전처럼 누르자마자 반찬으로 들어가지 않고, 검색 결과를 고른 것과 똑같이 선택만 된다.
        Text(
            text = "자주 먹는 반찬",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            commonSides.forEach { side ->
                FilterChip(
                    selected = selectedFood?.id == side.id,
                    onClick = { onSelectFood(side) },
                    label = { Text(side.name) },
                    modifier = Modifier.testTag("side_chip_${side.name}")
                )
            }
        }

        // ── ③ 섭취량 입력 + ④ "추가" 버튼 ──
        // 선택한 음식이 무엇인지, 입력한 g이면 몇 kcal인지 미리 보여주어 추가 전에 확인할 수 있게 한다.
        val pendingGrams = gramsInput.trim().toDoubleOrNull()
        Text(
            text = if (selectedFood == null) {
                "검색 결과나 반찬 칩에서 음식을 선택하세요."
            } else {
                val itemKcal = pendingGrams?.let {
                    " → ${NutritionCalculator.calculateItem(selectedFood, it).calories} kcal"
                }.orEmpty()
                "선택한 음식: ${selectedFood.name}$itemKcal"
            },
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (selectedFood != null) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.testTag("selected_food_label")
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = gramsInput,
                onValueChange = onGramsChange,
                label = { Text("섭취량 (g)") },
                // 소수점(예: 72.5g)도 입력할 수 있도록 Decimal 키보드를 쓰고,
                // 키보드의 완료 키로도 바로 추가할 수 있게 한다.
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = { if (canAddItem) onAddItem() }),
                // 숫자가 아니거나 0 이하인 값을 입력하면 빨간 테두리로 알려 준다.
                isError = gramsInput.isNotBlank() && (pendingGrams == null || pendingGrams <= 0.0),
                modifier = Modifier
                    .weight(1f)
                    .testTag("input_grams"),
                singleLine = true
            )
            Button(
                onClick = onAddItem,
                // 음식을 선택했고 섭취량이 0보다 클 때만 누를 수 있다 (ViewModel.canAddItem)
                enabled = canAddItem,
                modifier = Modifier.testTag("add_item_button")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("추가")
            }
        }

        // ── 추가한 음식 목록: 음식별 g·열량과 삭제 버튼 ──
        // 바깥 Column이 이미 verticalScroll이므로 LazyColumn 대신 forEach로 그린다(중첩 스크롤 예외 방지).
        Text(
            text = "추가한 음식 (${uiState.mealItems.size}개)",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
        if (uiState.mealItems.isEmpty()) {
            Text(
                text = "아직 추가한 음식이 없습니다. 첫 번째로 추가한 음식이 목록의 대표 이름이 됩니다.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            uiState.mealItems.forEachIndexed { index, item ->
                AddedItemRow(
                    item = item,
                    isMain = index == 0,
                    onRemove = { onRemoveItem(index) },
                    modifier = Modifier.testTag("added_item_$index"),
                    removeButtonModifier = Modifier.testTag("remove_item_$index")
                )
            }
        }

        // ── 저장 버튼 ──
        // 음식이 1개 이상이고 모든 섭취량이 0보다 클 때만 활성화 (DietUiState.canSave)
        Button(
            onClick = onSaveClick,
            enabled = uiState.canSave,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("save_meal_button")
        ) {
            Text("식단 기록 저장하기", fontWeight = FontWeight.Bold)
        }
    }
}

/**
 * 입력 화면의 "추가한 음식" 목록 한 줄: 음식 이름 · 섭취량(g) · 열량 · 삭제 버튼
 *
 * @param isMain 첫 번째 음식이면 true. 목록의 대표 이름이 되는 음식임을 "대표" 표시로 알려 준다.
 * @param removeButtonModifier UI 테스트에서 삭제 버튼을 정확히 찾을 수 있도록 testTag를 받기 위한 Modifier
 */
@Composable
private fun AddedItemRow(
    item: MealItem,
    isMain: Boolean,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
    removeButtonModifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isMain) "${item.food.name} (대표)" else item.food.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                // 음식별 열량 = 100g당 kcal × g / 100 (MealItem.nutrients)
                Text(
                    text = "${formatGrams(item.grams)}g · ${item.nutrients.calories} kcal",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onRemove, modifier = removeButtonModifier) {
                // contentDescription에 음식 이름을 넣어 TalkBack 사용자도 무엇을 지우는지 알 수 있게 한다.
                Icon(Icons.Default.Delete, contentDescription = "${item.food.name} 삭제")
            }
        }
    }
}

@Composable
private fun NutrientBadge(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = label, style = MaterialTheme.typography.labelMedium)
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
    }
}

/**
 * 3. 식사 분석하기 화면 (최근 1달 총 칼로리, 끼니별 분석 및 주간 영양 균형)
 */
@Composable
fun MealAnalysisScreen(uiState: DietUiState) {
    val analysis = uiState.periodAnalysis

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "최근 1달 간 총 칼로리 섭취량",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "${analysis.monthlyTotalCalories} kcal",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "탄수화물 ${analysis.monthlyCarbs}g · 단백질 ${analysis.monthlyProtein}g · 지방 ${analysis.monthlyFat}g",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "최근 1주일 영양 균형 현황",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "주간 누적 열량: ${analysis.weeklyTotalCalories} kcal",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(8.dp))
                MacroBalanceBar(
                    carbs = analysis.weeklyCarbs,
                    protein = analysis.weeklyProtein,
                    fat = analysis.weeklyFat
                )
            }
        }

        Text(
            text = "최근 1달 끼니 종류별 영양소 분석",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )

        MealType.entries.forEach { type ->
            val result = analysis.byMealType[type] ?: NutrientResult(0.0, 0.0, 0.0, 0.0)
            Card(
                modifier = Modifier.fillMaxWidth(),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = type.label,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${result.calories} kcal",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "탄수화물: ${result.carbs}g  |  단백질: ${result.protein}g  |  지방: ${result.fat}g",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    MacroBalanceBar(
                        carbs = result.carbs,
                        protein = result.protein,
                        fat = result.fat
                    )
                }
            }
        }

        Text(
            text = FoodRepository.DATA_SOURCE_NOTICE,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun MacroBalanceBar(carbs: Double, protein: Double, fat: Double) {
    val total = (carbs + protein + fat).coerceAtLeast(0.1)
    val cWeight = (carbs / total).toFloat().coerceAtLeast(0.02f)
    val pWeight = (protein / total).toFloat().coerceAtLeast(0.02f)
    val fWeight = (fat / total).toFloat().coerceAtLeast(0.02f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(10.dp)
            .clip(RoundedCornerShape(5.dp))
    ) {
        Box(modifier = Modifier.weight(cWeight).fillMaxHeight().background(Color(0xFF42A5F5)))
        Box(modifier = Modifier.weight(pWeight).fillMaxHeight().background(Color(0xFF66BB6A)))
        Box(modifier = Modifier.weight(fWeight).fillMaxHeight().background(Color(0xFFFFA726)))
    }
}