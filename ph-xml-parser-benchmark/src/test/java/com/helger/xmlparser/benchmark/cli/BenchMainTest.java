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
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.Test;

import com.helger.xmlparser.benchmark.cli.BenchReport.ETargetStatus;
import com.helger.xmlparser.benchmark.cli.BenchReport.FileResult;
import com.helger.xmlparser.benchmark.cli.BenchReport.TargetResult;

/**
 * Runs the whole tool with JMH (one forked JVM, minimal iterations) on a small file and a broken
 * file.
 *
 * @author Philip Helger
 */
public final class BenchMainTest
{
  @Test
  public void testRun () throws Exception
  {
    final Path aDir = Files.createDirectories (Path.of ("target", "bench-main-test"));
    final Path aGood = aDir.resolve ("good.xml");
    Files.writeString (aGood, "<?xml version='1.0'?><r xmlns='urn:x'><a b='1'>text</a><a b='2'/></r>", StandardCharsets.UTF_8);
    final Path aBroken = aDir.resolve ("broken.xml");
    Files.writeString (aBroken, "<r><a></b></r>", StandardCharsets.UTF_8);
    // ignored: no .xml extension
    Files.writeString (aDir.resolve ("readme.txt"), "not XML", StandardCharsets.UTF_8);

    final BenchOptions aOptions = BenchOptions.parse (new String [] { "--api",
                                                                      "sax",
                                                                      "--impl",
                                                                      "ph-xml-parser-fast",
                                                                      "--warmup",
                                                                      "0",
                                                                      "--iterations",
                                                                      "1",
                                                                      "--time",
                                                                      "1",
                                                                      "--jvm-args",
                                                                      "-Xmx256m",
                                                                      aDir.toString () });
    final BenchReport aReport = BenchMain.run (aOptions);
    assertNotNull (aReport);
    assertEquals (2, aReport.getFiles ().size ());

    // sorted: broken.xml first
    final FileResult aBrokenResult = aReport.getFiles ().get (0);
    assertTrue (aBrokenResult.getPath ().endsWith ("broken.xml"));
    assertEquals (1, aBrokenResult.getResults ().size ());
    final TargetResult aError = aBrokenResult.getResults ().get (0);
    assertEquals (ETargetStatus.ERROR, aError.getStatus ());
    assertNotNull (aError.getMessage ());
    assertNull (aError.getTimeNs ());

    final FileResult aGoodResult = aReport.getFiles ().get (1);
    assertEquals ("UTF-8", aGoodResult.getEncoding ());
    assertEquals (Boolean.FALSE, aGoodResult.getHasDoctype ());
    final TargetResult aOK = aGoodResult.getResults ().get (0);
    assertEquals (aOK.getMessage (), ETargetStatus.OK, aOK.getStatus ());
    assertEquals (3, aOK.getCounts ().getElements ());
    assertEquals (2, aOK.getCounts ().getAttributes ());
    assertNotNull (aOK.getTimeNs ());
    assertTrue (aOK.getTimeNs ().doubleValue () > 0);
  }
}
