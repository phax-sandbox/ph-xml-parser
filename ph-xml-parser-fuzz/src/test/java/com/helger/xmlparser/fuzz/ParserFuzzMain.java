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
package com.helger.xmlparser.fuzz;

import java.io.PrintWriter;

import org.junit.platform.engine.discovery.DiscoverySelectors;
import org.junit.platform.launcher.Launcher;
import org.junit.platform.launcher.LauncherDiscoveryRequest;
import org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder;
import org.junit.platform.launcher.core.LauncherFactory;
import org.junit.platform.launcher.listeners.SummaryGeneratingListener;
import org.junit.platform.launcher.listeners.TestExecutionSummary;

/**
 * Runs {@link ParserFuzzTest} in fuzzing mode from the IDE, as <code>mvn test -Pfuzz</code> does:
 * start it as a Java application with the project folder as working directory (the default of
 * Eclipse and IntelliJ), so that the corpus ends up in <code>.cifuzz-corpus</code> of this module.
 * A finding goes into <code>ParserFuzzTestInputs/fuzzParsers</code> as a regression input with the
 * fix. Running {@link ParserFuzzTest} as a JUnit test instead only replays the regression inputs.
 *
 * @author Philip Helger
 */
public final class ParserFuzzMain
{
  private ParserFuzzMain ()
  {}

  public static void main (final String [] args)
  {
    // Jazzer reads JAZZER_FUZZ from the environment or as system property, once when its classes
    // are loaded, so it must be set before the launcher is created
    System.setProperty ("JAZZER_FUZZ", "1");

    // the parser is in jars: without this Jazzer would only instrument the classes of this module
    if (System.getProperty ("jazzer.instrument") == null)
      System.setProperty ("jazzer.instrument", "com.helger.xmlparser.**");

    // JUnit's timeout would apply to the whole fuzzing run; Jazzer hands the @Timeout to libFuzzer
    // per input
    final LauncherDiscoveryRequest aRequest = LauncherDiscoveryRequestBuilder.request ()
                                                                             .selectors (DiscoverySelectors.selectClass (ParserFuzzTest.class))
                                                                             .configurationParameter ("junit.jupiter.execution.timeout.mode",
                                                                                                      "disabled")
                                                                             .build ();
    final SummaryGeneratingListener aListener = new SummaryGeneratingListener ();
    final Launcher aLauncher = LauncherFactory.create ();
    aLauncher.execute (aRequest, aListener);

    final TestExecutionSummary aSummary = aListener.getSummary ();
    final PrintWriter aPW = new PrintWriter (System.out, true);
    aSummary.printTo (aPW);
    aSummary.printFailuresTo (aPW, 50);
    System.exit (aSummary.getTotalFailureCount () == 0 ? 0 : 1);
  }
}
