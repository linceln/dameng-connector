package org.devlive.connector.dameng.logminer;

import org.junit.Assert;
import org.junit.Test;

public class LogMinerHelperTest
{
    @Test
    public void shouldUseNewForFirstLogFile()
    {
        Assert.assertEquals("1", LogMinerHelper.logFileOptionForIndex(0));
    }

    @Test
    public void shouldUseAddFileForSubsequentLogFiles()
    {
        Assert.assertEquals("3", LogMinerHelper.logFileOptionForIndex(1));
        Assert.assertEquals("3", LogMinerHelper.logFileOptionForIndex(999));
    }
}
