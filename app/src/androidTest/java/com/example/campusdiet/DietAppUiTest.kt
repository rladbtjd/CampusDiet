package com.example.campusdiet

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.example.campusdiet.ui.CampusDietApp
import org.junit.Rule
import org.junit.Test

class DietAppUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun uiTest01_displaysDataSourceAttributionAndSummary() {
        composeTestRule.setContent {
            CampusDietApp()
        }

        // 화면 상단에 식품의약품안전처 데이터 출처가 표시되는지 검증
        composeTestRule.onNodeWithText("식품의약품안전처", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("날짜별 열량 및 끼니 수 요약").assertIsDisplayed()
    }

    @Test
    fun uiTest02_clickMealItemOpensDetailNutritionDialog() {
        composeTestRule.setContent {
            CampusDietApp()
        }

        // 목록에서 '제육볶음'(샘플 점심의 첫 음식 = 대표 이름) 항목을 터치하면 상세 다이얼로그가 열린다
        composeTestRule.onNodeWithTag("meal_item_제육볶음").performClick()

        // 음식별 내역: 샘플 점심은 제육볶음·쌀밥·콩나물무침 3개이고, 첫 블록이 제육볶음이어야 한다
        composeTestRule.onNodeWithText("음식별 섭취 내역 (3개)").assertIsDisplayed()
        composeTestRule
            .onNode(hasText("제육볶음") and hasAnyAncestor(hasTestTag("detail_item_0")))
            .assertExists()
        composeTestRule.onNodeWithTag("detail_item_2").assertExists()

        // 합계 영역: 다이얼로그가 스크롤될 수 있으므로 스크롤한 뒤 표시 여부를 확인한다
        composeTestRule.onNodeWithTag("detail_total_calories")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextContains("섭취 열량:", substring = true)
        composeTestRule.onNodeWithText("• 탄수화물:", substring = true).assertExists()
    }

    @Test
    fun uiTest03_addingFoodsUpdatesPreviewWithSum() {
        composeTestRule.setContent {
            CampusDietApp()
        }
        composeTestRule.onNodeWithText("음식 입력").performClick()

        // 처음에는 추가한 음식이 없으므로 저장 버튼이 비활성화되어 있어야 한다
        composeTestRule.onNodeWithTag("save_meal_button").performScrollTo().assertIsNotEnabled()

        // 쌀밥 210g 추가 → 166 × 2.1 = 348.6kcal
        addFood(searchText = "쌀밥", foodName = "쌀밥", grams = "210")
        composeTestRule.onNodeWithTag("live_preview_title")
            .assertTextContains("348.6 kcal", substring = true)

        // 돈가스 150g 추가 → 합계 348.6 + 420.0 = 768.6kcal (평균이 아니라 합계)
        addFood(searchText = "돈가스", foodName = "돈가스", grams = "150")
        composeTestRule.onNodeWithTag("live_preview_title")
            .assertTextContains("768.6 kcal", substring = true)

        // 추가한 목록에 음식별 g·열량이 보이고, 저장 버튼이 활성화되어야 한다
        composeTestRule.onNodeWithText("210g · 348.6 kcal").assertExists()
        composeTestRule.onNodeWithText("150g · 420.0 kcal").assertExists()
        composeTestRule.onNodeWithTag("save_meal_button").performScrollTo().assertIsEnabled()
    }

    @Test
    fun uiTest04_removingFoodsUpdatesPreviewAndDisablesSave() {
        composeTestRule.setContent {
            CampusDietApp()
        }
        composeTestRule.onNodeWithText("음식 입력").performClick()

        addFood(searchText = "쌀밥", foodName = "쌀밥", grams = "210")
        addFood(searchText = "돈가스", foodName = "돈가스", grams = "150")

        // 첫 번째(쌀밥) 삭제 → 돈가스만 남아 420.0kcal
        composeTestRule.onNodeWithTag("remove_item_0").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("live_preview_title")
            .assertTextContains("420.0 kcal", substring = true)

        // 남은 하나도 삭제 → 합계 0, 저장 버튼 비활성화
        // ("420.0 kcal"도 "0.0 kcal"을 포함하므로 괄호까지 넣어 정확히 0인지 확인한다)
        composeTestRule.onNodeWithTag("remove_item_0").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("live_preview_title")
            .assertTextContains("(0.0 kcal)", substring = true)
        composeTestRule.onNodeWithTag("save_meal_button").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun uiTest05_sideChipOnlySelectsThenAddAndSave() {
        composeTestRule.setContent {
            CampusDietApp()
        }
        composeTestRule.onNodeWithText("음식 입력").performClick()

        // 자주 먹는 반찬 칩은 누르면 "선택"만 되고 목록에는 들어가지 않아야 한다
        composeTestRule.onNodeWithTag("side_chip_콩나물무침").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("selected_food_label")
            .assertTextContains("콩나물무침", substring = true)
        composeTestRule.onNodeWithText("추가한 음식 (0개)").assertExists()

        // 섭취량 70g 입력 후 추가 → 69 × 0.7 = 48.3kcal
        composeTestRule.onNodeWithTag("input_grams").performScrollTo().performTextInput("70")
        composeTestRule.onNodeWithTag("add_item_button").performScrollTo().performClick()
        composeTestRule.onNodeWithText("추가한 음식 (1개)").assertExists()
        composeTestRule.onNodeWithTag("live_preview_title")
            .assertTextContains("48.3 kcal", substring = true)

        // 저장하면 식사 기록 탭으로 돌아가고, 첫 음식 이름(콩나물무침)으로 목록에 나타나야 한다
        composeTestRule.onNodeWithTag("save_meal_button").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("meal_item_콩나물무침").assertExists()
    }

    /**
     * 입력 화면에서 "검색 → 검색 결과 선택 → 섭취량 입력 → 추가" 한 사이클을 수행하는 도우미.
     * 입력 화면은 세로 스크롤 화면이라 대상이 화면 밖에 있을 수 있으므로 매번 performScrollTo로 스크롤한다.
     */
    private fun addFood(searchText: String, foodName: String, grams: String) {
        composeTestRule.onNodeWithTag("input_food_search").performScrollTo().performTextClearance()
        composeTestRule.onNodeWithTag("input_food_search").performTextInput(searchText)
        composeTestRule.onNodeWithTag("search_result_$foodName").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("input_grams").performScrollTo().performTextClearance()
        composeTestRule.onNodeWithTag("input_grams").performTextInput(grams)
        composeTestRule.onNodeWithTag("add_item_button").performScrollTo().performClick()
    }
}
