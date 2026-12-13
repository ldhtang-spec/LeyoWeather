package com.leyou.weather;

import static com.leyou.weather.Meteo.*;
import static org.junit.Assert.*;

import org.junit.Test;

public class MeteoTest {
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
