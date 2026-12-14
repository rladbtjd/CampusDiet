package com.example.campusdiet

import com.example.campusdiet.data.FoodRepository
import com.example.campusdiet.model.FoodNutritionInfo
import com.example.campusdiet.model.MealItem
import com.example.campusdiet.model.MealRecord
import com.example.campusdiet.model.MealType
import com.example.campusdiet.model.NutritionCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class NutritionCalculatorTest {

    // 식약처 공식 DB 실제 기준 데이터 사용 (100g당 값)
    // 쌀밥: 166kcal, 탄수화물 37.33g, 단백질 3.36g, 지방 0.32g
    private val sampleRice = FoodNutritionInfo(1, "쌀밥", "밥류", 166.0, 37.33, 3.36, 0.32, "D301-022000000-0001")
    // 돈가스: 280kcal, 탄수화물 15.89g, 단백질 13.85g, 지방 17.94g
    private val samplePorkCutlet = FoodNutritionInfo(52, "돈가스", "튀김류", 280.0, 15.89, 13.85, 17.94, "D312-550000000-0002")
    // 깍두기: 33kcal (열량이 매우 낮은 반찬 → 예전 평균 방식에서 합계를 끌어내리던 원인)
    private val sampleKkakdugi = FoodNutritionInfo(68, "깍두기", "김치류", 33.0, 4.24, 1.56, 1.06, "D115-665000000-0001")

    // ── calculateItem: 음식 1개 = 100g당 값 × g / 100 ──

    @Test
    fun test01_calculateItem_exact100g() {
        // 100g이면 100g당 값이 그대로 나와야 한다 (소수점 첫째 자리 반올림)
        val result = NutritionCalculator.calculateItem(sampleRice, 100.0)
        assertEquals(166.0, result.calories, 0.1)
        assertEquals(37.3, result.carbs, 0.1)
        assertEquals(3.4, result.protein, 0.1)
        assertEquals(0.3, result.fat, 0.1)
    }

    @Test
    fun test02_calculateItem_custom250g() {
        // 166 × 250 / 100 = 415.0kcal, 37.33 × 2.5 = 93.3g
        val result = NutritionCalculator.calculateItem(sampleRice, 250.0)
        assertEquals(415.0, result.calories, 0.1)
        assertEquals(93.3, result.carbs, 0.1)
    }

    // ── calculateMeal: 음식별 값의 합계 (평균 방식 test03을 대체) ──

    @Test
    fun test03_calculateMeal_riceAndPorkCutlet_sumsPerItemValues() {
        // 쌀밥 210g = 166 × 2.1 = 348.6kcal, 돈가스 150g = 280 × 1.5 = 420.0kcal → 합계 768.6kcal
        val items = listOf(
            MealItem(sampleRice, 210.0),
            MealItem(samplePorkCutlet, 150.0)
        )
        val result = NutritionCalculator.calculateMeal(items)
        assertEquals(768.6, result.calories, 0.01)
    }

    @Test
    fun test04_calculateItem_zeroGrams_returnsAllZeros() {
        val result = NutritionCalculator.calculateItem(sampleRice, 0.0)
        assertEquals(0.0, result.calories, 0.01)
        assertEquals(0.0, result.carbs, 0.01)
        assertEquals(0.0, result.protein, 0.01)
        assertEquals(0.0, result.fat, 0.01)
    }

    @Test
    fun test05_calculateItem_negativeGrams_clampedToZero() {
        // 잘못된 음수 입력은 0g으로 보정되어 음수 열량이 나오지 않아야 한다
        val result = NutritionCalculator.calculateItem(sampleRice, -50.0)
        assertEquals(0.0, result.calories, 0.01)
    }

    // ── 음식 추가 시 합계 열량이 줄지 않음 (임의 추정치 test06을 대체) ──

    @Test
    fun test06_calculateMeal_addingFoodNeverDecreasesCalories() {
        val before = NutritionCalculator.calculateMeal(
            listOf(MealItem(sampleRice, 210.0), MealItem(samplePorkCutlet, 150.0))
        )
        val after = NutritionCalculator.calculateMeal(
            listOf(
                MealItem(sampleRice, 210.0),
                MealItem(samplePorkCutlet, 150.0),
                MealItem(sampleKkakdugi, 30.0)
            )
        )
        // 깍두기 30g = 33 × 0.3 = 9.9kcal → 768.6 + 9.9 = 778.5kcal
        // (예전 평균 방식에서는 802.8 → 622.7kcal로 오히려 줄어드는 버그가 있었다)
        assertEquals(778.5, after.calories, 0.01)
        assertTrue("음식을 추가했는데 열량이 줄어듦", after.calories >= before.calories)
    }

    // ── 날짜별 요약 / 기간 분석 (기존 동작 유지 확인) ──

    @Test
    fun test07_summarizeByDate_countsMealsAndSumsCaloriesPerDay() {
        val d1 = LocalDate.of(2026, 12, 10)
        val d2 = LocalDate.of(2026, 12, 11)
        val records = listOf(
            createRecord(d1, MealType.BREAKFAST, 400.0, 50.0, 15.0, 10.0),
            createRecord(d1, MealType.LUNCH, 700.0, 90.0, 30.0, 20.0),
            createRecord(d2, MealType.DINNER, 600.0, 70.0, 25.0, 18.0)
        )
        val summaries = NutritionCalculator.summarizeByDate(records)
        assertEquals(2, summaries.size)
        assertEquals(d2, summaries[0].date)
        assertEquals(1, summaries[0].mealCount)
        assertEquals(1100.0, summaries[1].totalCalories, 0.1)
        assertEquals(2, summaries[1].mealCount)
    }

    @Test
    fun test08_summarizeByDate_emptyRecordsReturnsEmptyList() {
        val summaries = NutritionCalculator.summarizeByDate(emptyList())
        assertTrue(summaries.isEmpty())
    }

    @Test
    fun test09_analyzePeriod_filtersRecordsOlderThan30Days() {
        val ref = LocalDate.of(2026, 12, 15)
        val records = listOf(
            createRecord(ref.minusDays(5), MealType.LUNCH, 500.0, 60.0, 20.0, 15.0),
            createRecord(ref.minusDays(35), MealType.DINNER, 900.0, 100.0, 40.0, 30.0)
        )
        val analysis = NutritionCalculator.analyzePeriod(records, ref)
        assertEquals(500.0, analysis.monthlyTotalCalories, 0.1)
    }

    @Test
    fun test10_analyzePeriod_includesExact30thDayBoundary() {
        val ref = LocalDate.of(2026, 12, 15)
        val records = listOf(
            createRecord(ref.minusDays(29), MealType.BREAKFAST, 350.0, 45.0, 12.0, 8.0)
        )
        val analysis = NutritionCalculator.analyzePeriod(records, ref)
        assertEquals(350.0, analysis.monthlyTotalCalories, 0.1)
    }

    @Test
    fun test11_analyzePeriod_breaksDownNutrientsByMealType() {
        val ref = LocalDate.of(2026, 12, 15)
        val records = listOf(
            createRecord(ref, MealType.BREAKFAST, 300.0, 40.0, 10.0, 8.0),
            createRecord(ref, MealType.LUNCH, 700.0, 80.0, 35.0, 22.0),
            createRecord(ref, MealType.SNACK, 150.0, 20.0, 5.0, 4.0)
        )
        val analysis = NutritionCalculator.analyzePeriod(records, ref)
        assertEquals(300.0, analysis.byMealType[MealType.BREAKFAST]!!.calories, 0.1)
        assertEquals(80.0, analysis.byMealType[MealType.LUNCH]!!.carbs, 0.1)
        assertEquals(0.0, analysis.byMealType[MealType.DINNER]!!.calories, 0.1)
        assertEquals(150.0, analysis.byMealType[MealType.SNACK]!!.calories, 0.1)
    }

    @Test
    fun test12_analyzePeriod_calculatesWeeklyCaloriesSeparatelyFromMonthly() {
        val ref = LocalDate.of(2026, 12, 15)
        val records = listOf(
            createRecord(ref.minusDays(2), MealType.LUNCH, 600.0, 70.0, 25.0, 15.0),
            createRecord(ref.minusDays(15), MealType.DINNER, 800.0, 90.0, 35.0, 25.0)
        )
        val analysis = NutritionCalculator.analyzePeriod(records, ref)
        assertEquals(600.0, analysis.weeklyTotalCalories, 0.1)
        assertEquals(1400.0, analysis.monthlyTotalCalories, 0.1)
    }

    // ── 식약처 DB ──

    @Test
    fun test13_foodRepository_contains100OfficialFoodItems() {
        assertEquals(100, FoodRepository.foodItems.size)
        assertTrue(FoodRepository.foodItems.all { it.foodCode.startsWith("D") })
    }

    @Test
    fun test14_foodRepository_searchFindsMatchingItems() {
        val results = FoodRepository.findByName("돈가스")
        assertTrue(results.any { it.name == "돈가스" && it.kcalPer100g == 280.0 })
    }

    // ── 빈 목록 ──

    @Test
    fun test15_calculateMeal_emptyItems_returnsAllZeros() {
        // 음식이 하나도 없으면 임의 추정치 없이 모두 0이어야 한다
        val result = NutritionCalculator.calculateMeal(emptyList())
        assertEquals(0.0, result.calories, 0.01)
        assertEquals(0.0, result.carbs, 0.01)
        assertEquals(0.0, result.protein, 0.01)
        assertEquals(0.0, result.fat, 0.01)
    }

    @Test
    fun test16_foodRepository_allFoodsUse100gServingBase() {
        // 계산기는 "100g당 값 × g / 100"이므로 100ml 기준 항목이 하나라도 섞이면 g 입력과 단위가 어긋난다.
        // 나중에 음식을 추가·교체하다가 100ml 항목이 다시 들어오면 이 테스트가 실패해 바로 알려 준다.
        val non100g = FoodRepository.foodItems.filter { it.servingBase != "100g" }
        assertTrue(
            "100g 기준이 아닌 음식: ${non100g.joinToString { "${it.id}:${it.name}(${it.servingBase})" }}",
            non100g.isEmpty()
        )
    }

    /**
     * 통계 테스트용 기록 생성 도우미.
     *
     * MealRecord는 이제 열량을 직접 받지 않고 items로부터 계산한다.
     * 그래서 "100g당 값 = 원하는 값"인 테스트용 음식을 100g 섭취한 것으로 만들면
     * calculateItem(…, 100g) 결과가 넘겨준 숫자와 정확히 같아져, 기존 test07~12의 기대값을 그대로 쓸 수 있다.
     */
    private fun createRecord(
        date: LocalDate,
        type: MealType,
        kcal: Double,
        carbs: Double,
        protein: Double,
        fat: Double
    ) = MealRecord(
        date = date,
        time = LocalTime.of(12, 0),
        mealType = type,
        items = listOf(
            MealItem(
                food = FoodNutritionInfo(0, "테스트음식", "테스트", kcal, carbs, protein, fat),
                grams = 100.0
            )
        )
    )
}
