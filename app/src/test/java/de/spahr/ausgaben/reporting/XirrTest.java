package de.spahr.ausgaben.reporting;

import org.junit.Test;

public class XirrTest {
    @Test public void multipleRootsAreRetainedForDisclosure(){
        Xirr.Result result=Xirr.solve(java.util.Arrays.asList(new Xirr.Flow(0,-10000000),
                new Xirr.Flow(365,23000000),new Xirr.Flow(730,-13200000)));
        org.junit.Assert.assertEquals(Xirr.Status.MULTIPLE_ROOTS,result.status);
        org.junit.Assert.assertNull(result.rate);
        java.util.List<Double> rates=new java.util.ArrayList<>(result.candidates);
        java.util.Collections.sort(rates);
        org.junit.Assert.assertEquals(2,rates.size());
        org.junit.Assert.assertEquals(.10,rates.get(0),1e-8);
        org.junit.Assert.assertEquals(.20,rates.get(1),1e-8);
    }
    @Test public void returnScenarios() { XirrChecks.main(new String[0]); }
}
