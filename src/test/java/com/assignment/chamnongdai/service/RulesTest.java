package com.assignment.chamnongdai.service;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.*;
class RulesTest {
    @Test void originalCurrencyPrecision(){assertEquals(new BigDecimal("50.00"),Rules.money("50","USD",true));assertEquals(new BigDecimal("100000"),Rules.money("100000","KHR",true));assertThrows(IllegalArgumentException.class,()->Rules.money("1.5","KHR",true));assertThrows(IllegalArgumentException.class,()->Rules.money("0.001","USD",true));}
    @Test void invalidAmounts(){assertThrows(IllegalArgumentException.class,()->Rules.money("-1","USD",true));assertThrows(IllegalArgumentException.class,()->Rules.money("0","USD",true));assertThrows(IllegalArgumentException.class,()->Rules.rate("0"));assertThrows(IllegalArgumentException.class,()->Rules.choice("OTHER","USD","KHR"));}
    @Test void countAndText(){assertEquals("Dara",Rules.text(" Dara ",20));assertThrows(IllegalArgumentException.class,()->Rules.count(-1));assertThrows(IllegalArgumentException.class,()->Rules.text("",10));}
}
