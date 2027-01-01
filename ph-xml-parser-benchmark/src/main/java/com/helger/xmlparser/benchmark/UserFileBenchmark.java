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

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Level;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;

import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.xmlparser.benchmark.ParseTargets.IParseWorker;
import com.helger.xmlparser.benchmark.ParseTargets.ParseTarget;

/**
 * Parse throughput of one target ({@link ParseTargets}) on one file of the user. Run by the command
 * line tool ({@link com.helger.xmlparser.benchmark.cli.BenchMain}), which sets all parameters, the
 * iterations and the forks at runtime.
 *
 * @author Philip Helger
 */
@NotThreadSafe ("JMH state with Scope.Thread")
@State (Scope.Thread)
@BenchmarkMode (Mode.AverageTime)
@OutputTimeUnit (TimeUnit.MICROSECONDS)
public class UserFileBenchmark
{
  /** "api:implementation" */
  @Param ({ "sax:jdk" })
  public String target;

  /** Absolute path of the document */
  @Param ({ "" })
  public String file;

  /** "true" to resolve external entities and DTDs to empty content */
  @Param ({ "true" })
  public String blockExternal;

  private byte [] m_aBytes;
  private String m_sSystemID;
  private IParseWorker m_aWorker;

  @Setup (Level.Trial)
  public void setup () throws Exception
  {
    final ParseTarget aTarget = ParseTargets.getFromIDOrNull (target);
    if (aTarget == null)
      throw new IllegalArgumentException ("Unknown target '" + target + "'");
    final Path aPath = Path.of (file);
    m_aBytes = Files.readAllBytes (aPath);
    m_sSystemID = aPath.toUri ().toString ();
    m_aWorker = aTarget.createWorker (Boolean.parseBoolean (blockExternal));
  }

  @Benchmark
  public long parse () throws Exception
  {
    return m_aWorker.parse (m_aBytes, m_sSystemID);
  }
}
