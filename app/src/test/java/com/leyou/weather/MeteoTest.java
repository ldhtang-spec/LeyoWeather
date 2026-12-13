package com.leyou.weather;

import static com.leyou.weather.Meteo.*;
import static org.junit.Assert.*;

import org.junit.Test;

public class MeteoTest {
  @Test
  public void scrollFadeIsContinuousAndReversible() {
    assertEquals(0f, edgeAlpha(-10, 100), 0f);
    assertEquals(.5f, edgeAlpha(50, 100), .0001f);
    assertEquals(1f, edgeAlpha(130, 100), 0f);
    for (int i = 1; i <= 100; i++) assertTrue(edgeAlpha(i, 100) >= edgeAlpha(i - 1, 100));
  }

  @Test
  public void compactDistrict() {
    assertEquals("东城区", Places.homeTitle("北京市 东城区"));
    assertEquals("抚松县", Places.homeTitle("白山市抚松县"));
    assertEquals("西湖区附近", Places.homeTitle("杭州市 西湖区附近"));
    assertEquals("New York", Places.homeTitle("New York"));
  }

  @Test
  public void regionUsesPlaceNotDevice() {
    assertEquals(Air.Standard.CN, Air.regional("CN", "Asia/Shanghai"));
    assertEquals(Air.Standard.CN, Air.regional("", "Asia/Urumqi"));
    assertEquals(Air.Standard.EU, Air.regional("FR", "Europe/Paris"));
    assertEquals(Air.Standard.US, Air.regional("US", "America/Chicago"));
    assertEquals(Air.Standard.REFERENCE, Air.regional("JP", "Asia/Tokyo"));
    assertEquals(Air.Standard.REFERENCE, Air.regional("HK", "Asia/Hong_Kong"));
  }

  @Test
  public void hj633_2026_hourly() {
    assertEquals(50, Air.subIndex(0, 35));
    assertEquals(100, Air.subIndex(0, 60));
    assertEquals(101, Air.subIndex(0, 61));
    assertEquals(150, Air.subIndex(0, 115));
    assertEquals(100, Air.subIndex(1, 120));
    assertEquals(50, Air.subIndex(2, 160));
    assertEquals(100, Air.subIndex(3, 200));
    assertEquals(200, Air.subIndex(4, 920));
    assertEquals(50, Air.subIndex(5, 5000));
    assertEquals(100, Air.subIndex(0, 60.5));
    assertEquals(-1, Air.chinese(new double[] {Double.NaN, 25, 5, 5, 5, 500}));
    assertEquals(150, Air.chinese(new double[] {115, 25, Double.NaN, 5, 5, 500}));
    assertEquals("中度污染", Air.grade(Air.Standard.CN, 159));
    assertEquals("不健康", Air.grade(Air.Standard.US, 159));
  }

  @Test
  public void matchingWardrobeDetails() {
    assertTrue(accessories(false, 6).contains("冬靴"));
    assertTrue(accessories(true, 2).contains("遮阳帽"));
    assertFalse(accessories(true, 2).contains("短裤"));
    assertTrue(accessories(false, 2).contains("短裤"));
  }

  @Test
  public void lunarLabels() {
    assertEquals("正月初一", lunarDate(1, 1, false));
    assertEquals("闰六月初十", lunarDate(6, 10, true));
    assertEquals("二月十一日", lunarDate(2, 11, false));
    assertEquals("八月二十日", lunarDate(8, 20, false));
    assertEquals("冬月二十九日", lunarDate(11, 29, false));
    assertEquals("腊月三十日", lunarDate(12, 30, false));
  }

  @Test
  public void seasonalClothing() {
    assertEquals(0, wardrobe(4, false, 17, false, 8));
    assertEquals(1, wardrobe(7, false, 23, false, 8));
    assertEquals(2, wardrobe(10, false, 17, false, 8));
    assertEquals(3, wardrobe(12, false, -10, false, 8));
    assertEquals(3, wardrobe(7, false, 2, true, 8));
    assertEquals(1, wardrobe(1, true, 23, false, 8));
  }

  @Test
  public void offlineNames() throws Exception {
    String path = "src/main/assets/places.bin";
    try (java.io.InputStream in = new java.io.FileInputStream(path)) {
      Places.Label result = Places.nearest(in, 39.915, 116.404, true);
      assertNotNull(result);
      assertTrue(result.title(), result.title().contains("北京"));
      assertTrue(result.approximate());
      assertTrue(result.detail(), result.detail().contains("附近"));
    }
    try (java.io.InputStream in = new java.io.FileInputStream(path)) {
      assertNull(Places.nearest(in, 0, 0, true));
    }
    try (java.io.InputStream in = new java.io.FileInputStream(path)) {
      assertFalse(Places.nearest(in, 39.915, 116.404, false).detail().contains("街道"));
    }
  }

  @Test
  public void chineseAirGrades() {
    int[] values = {-1, 0, 50, 51, 100, 101, 150, 151, 159, 200, 201, 300, 301};
    String[] grades = {
      "暂无数据", "良好", "良好", "一般", "一般", "敏感人群需注意", "敏感人群需注意", "不健康", "不健康", "不健康", "非常不健康", "非常不健康",
      "危险"
    };
    for (int i = 0; i < values.length; i++) assertEquals(grades[i], airGrade(values[i]));
  }

  @Test
  public void temperatures() {
    assertEquals("-50°", temp(-50, false));
    assertEquals("32°", temp(0, true));
    assertEquals("—°", temp(Double.NaN, false));
  }

  @Test
  public void coordinates() {
    assertNull(coords("NaN,120"));
    assertNull(coords("91,22"));
    assertNull(coords("abc"));
    assertArrayEquals(new double[] {-90, 180}, coords("-90，180"), 0);
  }

  @Test
  public void compass() {
    assertEquals("北", dir(359));
    assertEquals("西", dir(270));
  }

  @Test
  public void phenomena() {
    assertTrue(snow(86));
    assertFalse(snow(82));
    assertEquals("冻雨", sky(66));
    assertEquals("雷雨", sky(95));
  }

  @Test
  public void phases() {
    assertEquals("满月", moon(14.8));
    assertEquals("新月", moon(29.5));
  }
}
