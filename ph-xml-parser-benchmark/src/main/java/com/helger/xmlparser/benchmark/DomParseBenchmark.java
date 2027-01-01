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

import java.util.concurrent.TimeUnit;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Level;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;

import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.xmlparser.benchmark.TreeModels.ITreeModel;

/**
 * Tree build throughput, and build plus a full traversal (the JDK's default DOM is deferred: it
 * creates node objects on first access, so a fair comparison includes reading the tree). Models:
 * see {@link TreeModels}.
 *
 * @author Philip Helger
 */
@NotThreadSafe ("JMH state with Scope.Thread")
@State (Scope.Thread)
@BenchmarkMode (Mode.AverageTime)
@OutputTimeUnit (TimeUnit.MICROSECONDS)
@Warmup (iterations = 4, time = 2)
@Measurement (iterations = 5, time = 2)
@Fork (value = 1, jvmArgs = { "-Xms4g", "-Xmx4g" })
public class DomParseBenchmark
{
  @Param ({ "invoice", "records", "prose", "attributes", "cjk", "invoice-20mb", "nested-50mb" })
  public String document;

  @Param ({ "jdk", "xerces", "saxon", "phoxtrot", "ph-xml-parser-fast", "ph-xml-parser-compact" })
  public String parser;

  private byte [] m_aBytes;
  private ITreeModel m_aModel;

  @Setup (Level.Trial)
  public void setup () throws Exception
  {
    m_aBytes = BenchData.getBytes (document);
    m_aModel = TreeModels.create (parser);
  }

  @Benchmark
  public Object build () throws Exception
  {
    return m_aModel.build (m_aBytes);
  }

  @Benchmark
  public long buildAndTraverse () throws Exception
  {
    return m_aModel.traverse (m_aModel.build (m_aBytes));
  }
}
