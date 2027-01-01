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
package com.helger.xmlparser.benchmark.cli;

import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.nio.file.Files;
import java.nio.file.Path;

import com.helger.annotation.concurrent.Immutable;
import com.helger.xmlparser.benchmark.ParseTargets;
import com.helger.xmlparser.benchmark.ParseTargets.ParseTarget;
import com.helger.xmlparser.benchmark.TreeModels;
import com.helger.xmlparser.benchmark.TreeModels.ITreeModel;

/**
 * Measures the retained heap of one parsed tree in its own JVM (started by {@link BenchMain}):
 * <code>RetainedHeapMain &lt;dom:impl&gt; &lt;file&gt; &lt;blockExternal&gt;</code>. Keeps several
 * copies of the tree alive (as many as fit in about 10 MB of input, at least one and at most 1,000),
 * reads every node
 * once (the JDK DOM is deferred, the compact DOM caches the node objects it hands out; the timed
 * workload does the same) and divides the heap growth after full GCs, like {@code DomMemoryMain}.
 * Prints the bytes per tree on stdout.
 *
 * @author Philip Helger
 */
@Immutable
public final class RetainedHeapMain
{
  private static final int INPUT_PER_MEASUREMENT = 10 * 1024 * 1024;
  /** Small documents: trees with preallocated chunks (Xerces) would otherwise fill the heap */
  private static final int MAX_COPIES = 1000;

  private RetainedHeapMain ()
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
    if (aArgs.length != 3)
      throw new IllegalArgumentException ("Usage: RetainedHeapMain <dom:impl> <file> <blockExternal>");
    final ParseTarget aTarget = ParseTargets.getFromIDOrNull (aArgs[0]);
    if (aTarget == null || !aTarget.getID ().startsWith ("dom:"))
      throw new IllegalArgumentException ("Not a DOM target: '" + aArgs[0] + "'");
    final Path aPath = Path.of (aArgs[1]);
    final byte [] aBytes = Files.readAllBytes (aPath);
    final String sSystemID = aPath.toUri ().toString ();
    final ITreeModel aModel = TreeModels.create (aTarget.impl (), Boolean.parseBoolean (aArgs[2]));
    // Load the classes outside the measurement
    aModel.traverse (aModel.build (aBytes, sSystemID));

    final int nCopies = Math.min (MAX_COPIES, Math.max (1, INPUT_PER_MEASUREMENT / Math.max (1, aBytes.length)));
    final Object [] aKeep = new Object [nCopies];
    final long nBefore = _usedAfterGC ();
    for (int i = 0; i < nCopies; i++)
    {
      aKeep[i] = aModel.build (aBytes, sSystemID);
      aModel.traverse (aKeep[i]);
    }
    final long nAfter = _usedAfterGC ();
    // keep alive until here
    if (aKeep[nCopies - 1] == null)
      throw new IllegalStateException ();
    // the result is the output of this tool
    System.out.println ((nAfter - nBefore) / nCopies);
  }
}
