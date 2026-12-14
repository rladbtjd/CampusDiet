package com.example.campusdiet.model

import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 식사 종류 분류 (분석 요구사항: 조식, 중식, 석식, 간식/음료)
 */
enum class MealType(val label: String) {
    BREAKFAST("조식"),
    LUNCH("중식"),
    DINNER("석식"),
    SNACK("간식/음료")
}

/**
 * 음식 영양성분 기준 데이터 (식품의약품안전처 전국통합식품영양성분정보(음식), 100g 기준(분석 함량))
 *
 * 모든 값은 100g 기준이어야 한다. NutritionCalculator.calculateItem이 "100g당 값 × g / 100"으로 계산하므로
 * 100ml 기준 값이 섞이면 g 입력과 단위가 맞지 않아 열량이 틀어진다. (단위 테스트 test16에서 검증)
 */
data class FoodNutritionInfo(
    val id: Int,
    val name: String,
    val category: String,
    val kcalPer100g: Double,
    val carbsPer100g: Double,
    val proteinPer100g: Double,
    val fatPer100g: Double,
    val foodCode: String = "",
    val servingBase: String = "100g"
)

/**
 * 1회 섭취 영양소 계산 결과
 */
data class NutrientResult(
    val calories: Double,
    val carbs: Double,
    val protein: Double,
    val fat: Double
) {
    companion object {
        // 음식이 하나도 없거나 섭취량이 0일 때 돌려줄 "모두 0" 결과.
        // 여러 곳(계산기, 화면 기본값)에서 같은 값을 쓰므로 상수로 한 번만 정의한다.
        val ZERO = NutrientResult(0.0, 0.0, 0.0, 0.0)
    }
}

/**
 * 한 끼 식사를 구성하는 음식 1개와 그 음식의 섭취량(g).
 *
 * 왜 필요한가:
 *  - 예전에는 식사 전체에 섭취량을 하나만 두고 주음식·반찬의 100g당 값을 "평균"내어 곱했기 때문에
 *    열량이 낮은 반찬(깍두기 등)을 추가하면 평균이 내려가 오히려 총 열량이 줄어드는 오류가 있었다.
 *  - 음식마다 자기 섭취량을 따로 가지게 하면 "음식별 영양소 = 100g당 값 × g / 100"을 구한 뒤
 *    단순히 더하기만 하면 되므로, 음식을 추가할수록 합계가 늘어나는 올바른 결과가 나온다.
 *
 * @property food  식약처 DB 100종 중 하나 (DB에 없는 음식은 담을 수 없도록 타입으로 강제)
 * @property grams 이 음식의 섭취량(g)
 */
data class MealItem(
    val food: FoodNutritionInfo,
    val grams: Double
) {
    /**
     * 이 음식 한 가지의 영양소.
     * 상세 다이얼로그·입력 화면 목록에서 음식별 kcal를 보여줄 때 사용한다.
     * data class는 불변이므로 생성 시 한 번만 계산해 두고 재사용한다(리컴포지션마다 재계산 방지).
     */
    val nutrients: NutrientResult = NutritionCalculator.calculateItem(food, grams)
}

/**
 * 개별 식사 기록 데이터 모델
 *
 * 저장하는 원본 데이터는 [items](음식 + 섭취량 목록)뿐이고,
 * 화면에서 쓰던 calories·carbs·protein·fat 등은 모두 items로부터 "계산된 값"으로 제공한다.
 *  - 이렇게 하면 열량 숫자와 음식 구성이 서로 어긋날 일이 없다(단일 진실 공급원).
 *  - 목록·분석 화면과 summarizeByDate/analyzePeriod는 기존처럼 record.calories 등을 그대로 읽으면 되므로
 *    수정 범위가 최소화된다.
 *
 * 아래 파생 프로퍼티들은 생성자 밖(클래스 본문)에 선언했기 때문에 data class의 equals/copy 대상이 아니다.
 * 즉 같은 items를 가진 기록은 같은 값으로 취급되고, copy(items = …) 하면 합계도 자동으로 다시 계산된다.
 */
data class MealRecord(
    val id: String = UUID.randomUUID().toString(),
    val date: LocalDate,
    val time: LocalTime,
    val mealType: MealType,
    val items: List<MealItem>,
    val photoUri: String? = null,
    val samplePhotoTag: String = "학식 정식"
) {
    /** 음식별 영양소를 모두 더한 이 식사의 합계 (생성 시 1회 계산) */
    val totals: NutrientResult = NutritionCalculator.calculateMeal(items)

    // ── 기존 화면/통계 코드 호환용 합계 프로퍼티 ──
    // MealHistoryScreen, MealAnalysisScreen, summarizeByDate, analyzePeriod가 이 이름들을 그대로 사용한다.
    val calories: Double get() = totals.calories
    val carbs: Double get() = totals.carbs
    val protein: Double get() = totals.protein
    val fat: Double get() = totals.fat

    /**
     * 목록에 표시할 대표 이름 = 첫 번째로 추가한 음식의 이름.
     * UI 테스트의 testTag("meal_item_${mainFoodName}")도 이 값을 사용한다.
     * items가 비는 경우는 저장 단계에서 막지만, 혹시 모를 상황에 화면이 깨지지 않도록 대체 문구를 둔다.
     */
    val mainFoodName: String
        get() = items.firstOrNull()?.food?.name ?: "음식 없음"

    /** 목록 카드의 "반찬: …" 문구용. 두 번째 음식부터를 쉼표로 이어 붙인다. */
    val sideDishes: String
        get() = items.drop(1).joinToString(", ") { it.food.name }.ifEmpty { "없음" }

    /** 이 식사에서 먹은 모든 음식 섭취량(g)의 합. 목록 카드에 "· 410g"처럼 표시한다. */
    val intakeGrams: Double
        get() = items.sumOf { it.grams }

    /** 대표 음식(첫 번째 음식)의 식약처 식품코드 */
    val foodCode: String
        get() = items.firstOrNull()?.food?.foodCode.orEmpty()
}

/**
 * 날짜별 열량 및 끼니 수 요약 정보
 */
data class DailySummary(
    val date: LocalDate,
    val totalCalories: Double,
    val mealCount: Int,
    val totalCarbs: Double,
    val totalProtein: Double,
    val totalFat: Double
)

/**
 * 최근 1개월 및 최근 1주일 영양 분석 결과
 */
data class PeriodAnalysis(
    val monthlyTotalCalories: Double,
    val monthlyCarbs: Double,
    val monthlyProtein: Double,
    val monthlyFat: Double,
    val weeklyTotalCalories: Double,
    val weeklyCarbs: Double,
    val weeklyProtein: Double,
    val weeklyFat: Double,
    val byMealType: Map<MealType, NutrientResult>
)

/**
 * 핵심 영양소 계산 및 식단 통계 분석 엔진
 */
object NutritionCalculator {

    // 소수점 첫째 자리까지 반올림 (화면에 "348.6 kcal"처럼 표시하기 위함)
    private fun Double.round1(): Double = (this * 10.0).roundToInt() / 10.0

    /**
     * 음식 1개의 영양소 계산: 100g당 값 × 섭취량(g) / 100
     *
     * - 섭취량이 음수로 들어오면(잘못된 입력) 0g으로 보정해 음수 열량이 나오지 않게 한다.
     * - 결과는 소수점 첫째 자리로 반올림한다. 화면에 보이는 음식별 값과 합계가 서로 맞아떨어지도록
     *   calculateMeal도 이 반올림된 값을 더한다.
     *
     * 예) 쌀밥(166kcal/100g) 210g → 166 × 210 / 100 = 348.6kcal
     */
    fun calculateItem(food: FoodNutritionInfo, grams: Double): NutrientResult {
        val ratio = max(0.0, grams) / 100.0
        return NutrientResult(
            calories = (food.kcalPer100g * ratio).round1(),
            carbs = (food.carbsPer100g * ratio).round1(),
            protein = (food.proteinPer100g * ratio).round1(),
            fat = (food.fatPer100g * ratio).round1()
        )
    }

    /**
     * 한 끼 식사의 영양소 합계 = 음식별 영양소(calculateItem)의 단순 합
     *
     * - 평균을 내지 않으므로, 어떤 음식을 추가하더라도 합계는 절대 줄어들지 않는다.
     *   예) 쌀밥 210g(348.6) + 돈가스 150g(420.0) = 768.6kcal, 여기에 깍두기 30g(9.9) 추가 → 778.5kcal
     * - 음식 목록이 비어 있으면 0을 돌려준다. (예전처럼 임의 추정치(150kcal/100g 등)를 넣지 않는다.)
     * - Double 덧셈에서 생기는 미세 오차(768.6000000001 등)를 없애기 위해 합계도 다시 반올림한다.
     */
    fun calculateMeal(items: List<MealItem>): NutrientResult {
        if (items.isEmpty()) return NutrientResult.ZERO
        val perItem = items.map { calculateItem(it.food, it.grams) }
        return NutrientResult(
            calories = perItem.sumOf { it.calories }.round1(),
            carbs = perItem.sumOf { it.carbs }.round1(),
            protein = perItem.sumOf { it.protein }.round1(),
            fat = perItem.sumOf { it.fat }.round1()
        )
    }

    /**
     * 식사 날짜별로 일일 총 열량과 끼니 수를 집계 (최신 날짜순 정렬)
     * MealRecord.calories 등이 items 합계로 계산되므로 이 함수는 수정 없이 그대로 동작한다.
     */
    fun summarizeByDate(records: List<MealRecord>): List<DailySummary> {
        return records
            .groupBy { it.date }
            .map { (date, dayRecords) ->
                DailySummary(
                    date = date,
                    totalCalories = dayRecords.sumOf { it.calories }.round1(),
                    mealCount = dayRecords.size,
                    totalCarbs = dayRecords.sumOf { it.carbs }.round1(),
                    totalProtein = dayRecords.sumOf { it.protein }.round1(),
                    totalFat = dayRecords.sumOf { it.fat }.round1()
                )
            }
            .sortedByDescending { it.date }
    }

    /**
     * 최근 1개월(기준일 포함 30일) 및 최근 1주일(7일) 영양 섭취 현황 분석
     * summarizeByDate와 마찬가지로 기록의 합계 프로퍼티만 사용하므로 기존 동작이 유지된다.
     */
    fun analyzePeriod(
        records: List<MealRecord>,
        referenceDate: LocalDate = LocalDate.now()
    ): PeriodAnalysis {
        val monthStart = referenceDate.minusDays(29)
        val weekStart = referenceDate.minusDays(6)

        val monthlyRecords = records.filter {
            !it.date.isBefore(monthStart) && !it.date.isAfter(referenceDate)
        }
        val weeklyRecords = records.filter {
            !it.date.isBefore(weekStart) && !it.date.isAfter(referenceDate)
        }

        val byType = MealType.entries.associateWith { type ->
            val filtered = monthlyRecords.filter { it.mealType == type }
            NutrientResult(
                calories = filtered.sumOf { it.calories }.round1(),
                carbs = filtered.sumOf { it.carbs }.round1(),
                protein = filtered.sumOf { it.protein }.round1(),
                fat = filtered.sumOf { it.fat }.round1()
            )
        }

        return PeriodAnalysis(
            monthlyTotalCalories = monthlyRecords.sumOf { it.calories }.round1(),
            monthlyCarbs = monthlyRecords.sumOf { it.carbs }.round1(),
            monthlyProtein = monthlyRecords.sumOf { it.protein }.round1(),
            monthlyFat = monthlyRecords.sumOf { it.fat }.round1(),
            weeklyTotalCalories = weeklyRecords.sumOf { it.calories }.round1(),
            weeklyCarbs = weeklyRecords.sumOf { it.carbs }.round1(),
            weeklyProtein = weeklyRecords.sumOf { it.protein }.round1(),
            weeklyFat = weeklyRecords.sumOf { it.fat }.round1(),
            byMealType = byType
        )
    }
}
