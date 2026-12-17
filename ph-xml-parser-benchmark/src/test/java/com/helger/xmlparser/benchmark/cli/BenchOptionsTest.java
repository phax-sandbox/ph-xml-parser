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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.List;
import java.util.Set;

import org.junit.Test;

import com.helger.xmlparser.benchmark.ParseTargets;

/**
 * Test class for class {@link BenchOptions}.
 *
 * @author Philip Helger
 */
public final class BenchOptionsTest
{
  private static void _assertInvalid (final String... aArgs)
  {
    try
    {
      BenchOptions.parse (aArgs);
      fail ("Expected an error for " + List.of (aArgs));
    }
    catch (final IllegalArgumentException ex)
    {
      // expected
      assertFalse (ex.getMessage ().isEmpty ());
    }
  }

  @Test
  public void testDefaults ()
  {
    final BenchOptions aOptions = BenchOptions.parse (new String [] { "a.xml" });
    assertEquals (List.of ("a.xml"), aOptions.getPaths ());
    assertEquals (EPreset.QUICK, aOptions.getPreset ());
    assertEquals (1, aOptions.getForks ());
    assertEquals (2, aOptions.getWarmupIterations ());
    assertEquals (5, aOptions.getIterations ());
    assertEquals (1, aOptions.getSecondsPerIteration ());
    assertTrue (aOptions.isBlockExternal ());
    assertFalse (aOptions.isAlloc ());
    assertFalse (aOptions.isMemory ());
    assertEquals (BenchOptions.DEFAULT_JVM_ARGS, aOptions.getJvmArgs ());
    assertEquals (Set.of (EOutputFormat.TEXT), aOptions.getFormats ());
    assertNull (aOptions.getOutput ());
    assertFalse (aOptions.isImplExplicit ());
    // everything is selected
    ParseTargets.getAll ().forEach (t -> assertTrue (aOptions.isSelected (t)));
  }

  @Test
  public void testAll ()
  {
    final BenchOptions aOptions = BenchOptions.parse (new String [] { "--api",
                                                                      "sax,dom",
                                                                      "--impl",
                                                                      "jdk",
                                                                      "--impl",
                                                                      "ph-xml-parser-fast",
                                                                      "--preset",
                                                                      "thorough",
                                                                      "--iterations",
                                                                      "7",
                                                                      "--time",
                                                                      "3",
                                                                      "--warmup",
                                                                      "0",
                                                                      "--alloc",
                                                                      "--memory",
                                                                      "--external",
                                                                      "on",
                                                                      "--jvm-args",
                                                                      " -Xmx8g  -XX:+UseParallelGC ",
                                                                      "--format",
                                                                      "md,json",
                                                                      "--format",
                                                                      "xml",
                                                                      "-o",
                                                                      "out/report",
                                                                      "dir1",
                                                                      "b.xml" });
    assertEquals (List.of ("dir1", "b.xml"), aOptions.getPaths ());
    assertEquals (EPreset.THOROUGH, aOptions.getPreset ());
    assertEquals (2, aOptions.getForks ());
    assertEquals (0, aOptions.getWarmupIterations ());
    assertEquals (7, aOptions.getIterations ());
    assertEquals (3, aOptions.getSecondsPerIteration ());
    assertTrue (aOptions.isAlloc ());
    assertTrue (aOptions.isMemory ());
    assertFalse (aOptions.isBlockExternal ());
    assertEquals (List.of ("-Xmx8g", "-XX:+UseParallelGC"), aOptions.getJvmArgs ());
    assertEquals (List.of (EOutputFormat.MARKDOWN, EOutputFormat.JSON, EOutputFormat.XML), List.copyOf (aOptions.getFormats ()));
    assertEquals ("out/report", aOptions.getOutput ());
    assertTrue (aOptions.isImplExplicit ());
    assertTrue (aOptions.isSelected (ParseTargets.getFromIDOrNull ("sax:jdk")));
    assertTrue (aOptions.isSelected (ParseTargets.getFromIDOrNull ("dom:ph-xml-parser-fast")));
    assertFalse (aOptions.isSelected (ParseTargets.getFromIDOrNull ("stax:jdk")));
    assertFalse (aOptions.isSelected (ParseTargets.getFromIDOrNull ("sax:woodstox")));
  }

  @Test
  public void testHelpAndListNeedNoFile ()
  {
    assertTrue (BenchOptions.parse (new String [] { "--help" }).isHelp ());
    assertTrue (BenchOptions.parse (new String [] { "-h" }).isHelp ());
    assertTrue (BenchOptions.parse (new String [] { "--list" }).isList ());
  }

  @Test
  public void testInvalid ()
  {
    _assertInvalid ();
    _assertInvalid ("--api", "sax");
    _assertInvalid ("--api", "json", "a.xml");
    _assertInvalid ("--impl", "unknown", "a.xml");
    _assertInvalid ("--preset", "slow", "a.xml");
    _assertInvalid ("--forks", "0", "a.xml");
    _assertInvalid ("--iterations", "x", "a.xml");
    _assertInvalid ("--external", "maybe", "a.xml");
    _assertInvalid ("--format", "pdf", "a.xml");
    _assertInvalid ("--unknown", "a.xml");
    _assertInvalid ("a.xml", "--time");
  }
}
