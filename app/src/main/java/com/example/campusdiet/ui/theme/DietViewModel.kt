package com.example.campusdiet.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.example.campusdiet.data.FoodRepository
import com.example.campusdiet.model.DailySummary
import com.example.campusdiet.model.FoodNutritionInfo
import com.example.campusdiet.model.MealItem
import com.example.campusdiet.model.MealRecord
import com.example.campusdiet.model.MealType
import com.example.campusdiet.model.NutrientResult
import com.example.campusdiet.model.NutritionCalculator
import com.example.campusdiet.model.PeriodAnalysis
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.time.LocalDate
import java.time.LocalTime

/**
 * 화면 전체가 공유하는 상태 (StateFlow로 노출)
 *
 * 식사 기록 목록, 상세 다이얼로그, 입력 중인 식사의 메타데이터(날짜·시간·끼니·사진)와
 * "지금까지 추가한 음식 목록(mealItems)"을 담는다.
 * 검색어처럼 키 입력마다 바뀌는 텍스트 필드 값은 여기 두지 않는다(아래 ViewModel 주석 참고).
 */
data class DietUiState(
    val records: List<MealRecord> = FoodRepository.getInitialSampleRecords(),
    val selectedRecordForDetail: MealRecord? = null,
    // ── 음식 입력 폼: 식사 메타데이터 ──
    val dateInput: LocalDate = LocalDate.now(),
    val timeInput: LocalTime = LocalTime.now().withSecond(0).withNano(0),
    val mealTypeInput: MealType = MealType.LUNCH,
    val photoUriInput: String? = null,
    val samplePhotoTagInput: String = "학식 정식",
    // ── 음식 입력 폼: "추가" 버튼으로 담은 음식 + 섭취량 목록 ──
    // 처음에는 비어 있고, 음식을 하나 이상 추가해야 저장할 수 있다.
    val mealItems: List<MealItem> = emptyList()
) {
    val dailySummaries: List<DailySummary>
        get() = NutritionCalculator.summarizeByDate(records)

    val periodAnalysis: PeriodAnalysis
        get() = NutritionCalculator.analyzePeriod(records)

    /**
     * 실시간 영양소 미리보기 = 추가한 음식들의 합계.
     * mealItems에서 바로 계산하는 파생 값이므로 별도로 저장·갱신할 필요가 없고,
     * 음식을 추가/삭제하는 순간 자동으로 최신 합계가 된다.
     */
    val livePreview: NutrientResult
        get() = NutritionCalculator.calculateMeal(mealItems)

    /**
     * 저장 버튼 활성화 조건: 음식이 1개 이상이고, 모든 음식의 섭취량이 0g보다 클 것.
     * (추가 단계에서도 0g 이하를 막지만, 저장 직전에 한 번 더 확인하는 안전장치 역할)
     */
    val canSave: Boolean
        get() = mealItems.isNotEmpty() && mealItems.all { it.grams > 0.0 }
}

class DietViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(DietUiState())
    val uiState: StateFlow<DietUiState> = _uiState.asStateFlow()

    // ───────────────────────────────────────────────────────────────
    // 음식 추가 폼 상태 (검색어 · 선택한 음식 · 섭취량 입력값)
    //
    // 왜 StateFlow가 아니라 mutableStateOf인가:
    //  - TextField 값을 StateFlow → collectAsState로 돌려받으면 값이 한 프레임 늦게 반영되어,
    //    한글처럼 IME가 글자를 "조합 중"인 상태에서 커서·조합 영역이 어긋나 글자가 깨지거나 사라질 수 있다.
    //  - mutableStateOf는 Compose 스냅샷 상태라서 onValueChange에서 바꾼 값이 같은 프레임에 즉시 반영되므로
    //    IME 조합이 끊기지 않는다. (Android 공식 가이드의 권장 방식)
    //  - 섭취량 입력칸도 같은 이유로 같은 방식으로 관리한다.
    // private set으로 외부에서는 읽기만 가능하고, 변경은 아래 함수를 통해서만 하게 한다.
    // ───────────────────────────────────────────────────────────────

    /** 음식 검색창에 입력된 문자열 */
    var searchQuery by mutableStateOf("")
        private set

    /** 검색 결과(또는 자주 먹는 반찬 칩)에서 선택한, 아직 목록에 추가하지 않은 음식 */
    var selectedFood by mutableStateOf<FoodNutritionInfo?>(null)
        private set

    /** 선택한 음식의 섭취량(g) 입력칸 문자열. 숫자 변환은 추가할 때 한다. */
    var gramsInput by mutableStateOf("")
        private set

    /**
     * 검색 결과: 식약처 DB 100종 안에서만 찾고, 화면이 넘치지 않도록 최대 8개만 보여준다.
     * searchQuery(스냅샷 상태)를 읽으므로 검색어가 바뀌면 이 값을 읽는 컴포저블이 자동으로 다시 그려진다.
     */
    val searchResults: List<FoodNutritionInfo>
        get() = FoodRepository.findByName(searchQuery).take(8)

    /** 입력칸의 섭취량을 숫자로 바꾼 값 (숫자가 아니면 null) */
    private val parsedGrams: Double?
        get() = gramsInput.trim().toDoubleOrNull()

    /**
     * "추가" 버튼 활성화 조건: DB에서 음식을 선택했고 섭취량이 0g보다 큰 숫자일 것.
     * DB에 없는 음식은 selectedFood에 들어갈 수 없으므로 임의 추정치 없이 DB 음식만 추가된다.
     */
    val canAddItem: Boolean
        get() = selectedFood != null && (parsedGrams ?: 0.0) > 0.0

    fun updateDate(newDate: LocalDate) {
        _uiState.update { it.copy(dateInput = newDate) }
    }

    fun updateTime(newTime: LocalTime) {
        _uiState.update { it.copy(timeInput = newTime) }
    }

    fun updateMealType(mealType: MealType) {
        _uiState.update { it.copy(mealTypeInput = mealType) }
    }

    /**
     * 검색어 변경.
     * 검색어를 다시 고치기 시작했다는 것은 다른 음식을 찾겠다는 뜻이므로 이전 선택을 해제한다.
     * (그래야 화면에 "선택한 음식"과 검색창 내용이 엉뚱하게 다른 상태로 남지 않는다.)
     */
    fun updateSearchQuery(query: String) {
        searchQuery = query
        if (selectedFood?.name != query.trim()) {
            selectedFood = null
        }
    }

    /**
     * 검색 결과 항목이나 자주 먹는 반찬 칩을 눌렀을 때 호출.
     * 음식을 "선택"만 하고 목록에는 넣지 않는다. 사용자가 섭취량을 입력하고 "추가"를 눌러야 목록에 들어간다.
     * 검색창에도 선택한 이름을 채워 넣어 무엇을 골랐는지 바로 보이게 한다.
     */
    fun selectFood(food: FoodNutritionInfo) {
        selectedFood = food
        searchQuery = food.name
    }

    /** 섭취량 입력칸 변경 (문자열 그대로 보관, 검증은 canAddItem/addSelectedItem에서) */
    fun updateGramsInput(text: String) {
        gramsInput = text
    }

    /**
     * 선택한 음식 + 입력한 섭취량을 식사 목록(mealItems)에 추가한다.
     * 주음식이든 반찬이든 모두 이 한 가지 방법으로 추가하며, 목록의 첫 번째 음식이 대표 이름이 된다.
     *
     * @return 추가에 성공하면 true, 조건(음식 선택·섭취량 > 0)을 만족하지 않으면 false
     */
    fun addSelectedItem(): Boolean {
        val food = selectedFood ?: return false
        val grams = parsedGrams ?: return false
        if (grams <= 0.0) return false

        _uiState.update { it.copy(mealItems = it.mealItems + MealItem(food, grams)) }

        // 다음 음식을 바로 검색할 수 있도록 추가 폼을 비운다.
        clearAddForm()
        return true
    }

    /**
     * 목록에서 index 위치의 음식을 삭제한다.
     * 같은 음식을 두 번 추가할 수도 있으므로(예: 밥 두 공기) 음식 id가 아니라 위치로 지운다.
     */
    fun removeItemAt(index: Int) {
        _uiState.update { state ->
            if (index !in state.mealItems.indices) state
            else state.copy(mealItems = state.mealItems.filterIndexed { i, _ -> i != index })
        }
    }

    fun updatePhotoUri(uri: String?) {
        _uiState.update { it.copy(photoUriInput = uri) }
    }

    fun updateSamplePhotoTag(tag: String) {
        _uiState.update { it.copy(samplePhotoTagInput = tag, photoUriInput = null) }
    }

    /**
     * 현재 추가된 음식 목록으로 식사 기록을 만들어 맨 앞에 저장한다.
     * 열량·영양소는 MealRecord가 items로부터 직접 계산하므로 여기서 숫자를 따로 넘기지 않는다.
     *
     * @return 저장 성공 시 true (음식이 없거나 섭취량이 0 이하인 음식이 있으면 false)
     */
    fun saveMealRecord(): Boolean {
        val state = _uiState.value
        if (!state.canSave) return false

        val newRecord = MealRecord(
            date = state.dateInput,
            time = state.timeInput,
            mealType = state.mealTypeInput,
            items = state.mealItems,
            photoUri = state.photoUriInput,
            samplePhotoTag = state.samplePhotoTagInput
        )

        // 저장 후에는 다음 식사를 새로 입력할 수 있도록 음식 목록·사진·추가 폼을 초기화한다.
        _uiState.update {
            it.copy(
                records = listOf(newRecord) + it.records,
                mealItems = emptyList(),
                photoUriInput = null
            )
        }
        clearAddForm()
        return true
    }

    fun openDetailDialog(record: MealRecord) {
        _uiState.update { it.copy(selectedRecordForDetail = record) }
    }

    fun dismissDetailDialog() {
        _uiState.update { it.copy(selectedRecordForDetail = null) }
    }

    /** 검색어·선택 음식·섭취량 입력칸을 모두 비운다 (추가/저장 직후 공통 처리) */
    private fun clearAddForm() {
        searchQuery = ""
        selectedFood = null
        gramsInput = ""
    }
}
