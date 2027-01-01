/*
 * Copyright (C) 2026 Philip Helger (www.helger.com)
 * philip[at]helger[dot]com
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *         http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.helger.xmlparser.benchmark;

import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import com.helger.annotation.concurrent.Immutable;
import com.helger.xmlparser.benchmark.TreeModels.ITreeModel;

/**
 * Measures the retained heap of parsed trees:
 * <code>java DomMemoryMain [traverse] [document...]</code>. Each measurement keeps several copies
 * of the document alive (as many as fit in about 10 MB of input, at least one) and divides the heap
 * growth after full GCs. With "traverse", every node is read once before measuring (the JDK DOM is
 * deferred and creates its node objects on access; the compact DOM caches the node objects it hands
 * out). The time column is the wall clock time of the first (cold) parse of each model and is only
 * a rough hint; use {@link DomParseBenchmark} for speed.
 *
 * @author Philip Helger
 */
@Immutable
public final class DomMemoryMain
{
  private static final int INPUT_PER_MEASUREMENT = 10 * 1024 * 1024;

  private DomMemoryMain ()
  {}

  private static long _usedAfterGC () throws InterruptedException
  {
    final MemoryMXBean aBean = ManagementFactory.getMemoryMXBean ();
    long nUsed = Long.MAX_VALUE;
    for (int i = 0; i < 5; i++)
    {
      aBean.gc ();
      Thread.sleep (50);
      nUsed = Math.min (nUsed, aBean.getHeapMemoryUsage ().getUsed ());
    }
    return nUsed;
  }

  public static void main (final String [] aArgs) throws Exception
  {
    final List <String> aArgList = new ArrayList <> (Arrays.asList (aArgs));
    final boolean bTraverse = aArgList.remove ("traverse");
    final List <String> aDocs = aArgList.isEmpty () ? List.of ("invoice",
                                                               "records",
                                                               "prose",
                                                               "attributes",
                                                               "cjk",
                                                               "invoice-20mb",
                                                               "nested-50mb") : aArgList;
    final StringBuilder aOut = new StringBuilder ();
    aOut.append ("| Document | Size |");
    for (final String sModel : TreeModels.ALL)
      aOut.append (' ').append (sModel).append (" |");
    aOut.append ('\n');
    for (final String sDoc : aDocs)
    {
      final byte [] aBytes = BenchData.getBytes (sDoc);
      final int nCopies = Math.max (1, INPUT_PER_MEASUREMENT / aBytes.length);
      aOut.append ("| ")
          .append (sDoc)
          .append (" | ")
          .append (String.format (Locale.ROOT, "%.2f MB", Double.valueOf (aBytes.length / 1048576.0)))
          .append (" |");
      for (final String sModel : TreeModels.ALL)
      {
        final ITreeModel aModel = TreeModels.create (sModel);
        // Load the classes outside the measurement
        aModel.build (BenchData.getBytes ("invoice"));
        final Object [] aKeep = new Object [nCopies];
        final long nBefore = _usedAfterGC ();
        final long nStart = System.nanoTime ();
        for (int i = 0; i < nCopies; i++)
        {
          aKeep[i] = aModel.build (aBytes);
          if (bTraverse)
            aModel.traverse (aKeep[i]);
        }
        final long nMillis = (System.nanoTime () - nStart) / 1_000_000 / nCopies;
        final long nAfter = _usedAfterGC ();
        final double dMB = (nAfter - nBefore) / (double) nCopies / 1048576.0;
        aOut.append (' ').append (String.format (Locale.ROOT, "%.2f MB", Double.valueOf (dMB)));
        if (aBytes.length >= INPUT_PER_MEASUREMENT)
          aOut.append (" (").append (nMillis).append (" ms)");
        aOut.append (" |");
        // keep alive until here
        if (aKeep[nCopies - 1] == null)
          throw new IllegalStateException ();
      }
      aOut.append ('\n');
      System.err.println ("Finished " + sDoc);
    }
    // the result is the output of this tool
    System.out.print (aOut);
  }
}
