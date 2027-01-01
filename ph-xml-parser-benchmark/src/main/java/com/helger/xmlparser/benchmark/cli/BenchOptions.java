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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.xmlparser.benchmark.EParseApi;
import com.helger.xmlparser.benchmark.ParseTargets;
import com.helger.xmlparser.benchmark.ParseTargets.ParseTarget;

/**
 * The command line options of {@link BenchMain}, parsed by hand (no CLI library).
 *
 * @author Philip Helger
 */
@NotThreadSafe
public final class BenchOptions
{
  /** The JVM arguments of the forked measurement JVMs, if not set by the user */
  public static final List <String> DEFAULT_JVM_ARGS = List.of ("-Xms2g", "-Xmx2g");

  static final String USAGE = """
      Usage: java -jar ph-xml-parser-bench.jar [options] <file|directory>...

      Parses each XML file with every selected parser (SAX, StAX, DOM) and measures the time per
      parse with JMH. A directory means all *.xml files in it, recursively.

      Selection
        --api <list>          APIs to run: sax, stax, dom (comma separated, default: all)
        --impl <list>         implementations, e.g. jdk,woodstox,ph-xml-parser-fast (default: all)
        --list                list all targets with availability and version, then exit

      Measurement
        --preset <name>       quick (default): 1 fork, 2 warm-up and 5 measurement iterations of 1 s
                              default: 1 fork, 4 warm-up and 5 measurement iterations of 2 s
                              thorough: 2 forks, 4 warm-up and 5 measurement iterations of 2 s
        --forks <n>           override the forks of the preset
        --warmup <n>          override the warm-up iterations of the preset
        --iterations <n>      override the measurement iterations of the preset
        --time <seconds>      override the duration of one iteration
        --alloc               also measure the bytes allocated per parse (JMH GC profiler)
        --memory              also measure the retained heap of the DOM / tree targets
        --external <on|off>   off (default): every external DTD and entity is resolved to empty
                              content; on: each parser loads them with its default behaviour
        --jvm-args <args>     JVM arguments of the measurement JVMs (default: "-Xms2g -Xmx2g")
        --verbose             show the JMH output (on stderr)

      Output
        --format <list>       text (default), md, json, xml (comma separated or repeated)
        -o, --output <path>   write to a file instead of stdout; with several formats the
                              extension of each format is appended (path.txt, path.md, ...)
        -h, --help            show this help
      """;

  private final List <String> m_aPaths = new ArrayList <> ();
  private final Set <EParseApi> m_aApis = new LinkedHashSet <> ();
  private final Set <String> m_aImpls = new LinkedHashSet <> ();
  private boolean m_bList;
  private boolean m_bHelp;
  private EPreset m_ePreset = EPreset.QUICK;
  private Integer m_aForks;
  private Integer m_aWarmupIterations;
  private Integer m_aIterations;
  private Integer m_aSecondsPerIteration;
  private boolean m_bAlloc;
  private boolean m_bMemory;
  private boolean m_bBlockExternal = true;
  private List <String> m_aJvmArgs = DEFAULT_JVM_ARGS;
  private boolean m_bVerbose;
  private final Set <EOutputFormat> m_aFormats = new LinkedHashSet <> ();
  private String m_sOutput;

  private BenchOptions ()
  {}

  @NonNull
  private static String _value (@NonNull final String [] aArgs, final int nIndex)
  {
    if (nIndex + 1 >= aArgs.length)
      throw new IllegalArgumentException ("Option " + aArgs[nIndex] + " needs a value");
    return aArgs[nIndex + 1];
  }

  @NonNull
  private static List <String> _list (@NonNull final String sValue)
  {
    final List <String> ret = new ArrayList <> ();
    for (final String s : sValue.split (","))
      if (!s.isBlank ())
        ret.add (s.strip ());
    return ret;
  }

  @NonNull
  private static Integer _positive (@NonNull final String sOption, @NonNull final String sValue, final int nMin)
  {
    final int n;
    try
    {
      n = Integer.parseInt (sValue.strip ());
    }
    catch (final NumberFormatException ex)
    {
      throw new IllegalArgumentException ("Option " + sOption + " needs a number, not '" + sValue + "'");
    }
    if (n < nMin)
      throw new IllegalArgumentException ("Option " + sOption + " must be at least " + nMin);
    return Integer.valueOf (n);
  }

  /**
   * @param aArgs
   *        The command line
   * @return The parsed options
   * @throws IllegalArgumentException
   *         on invalid options, with a message for the user
   */
  @NonNull
  public static BenchOptions parse (@NonNull final String [] aArgs)
  {
    final BenchOptions ret = new BenchOptions ();
    int i = 0;
    while (i < aArgs.length)
    {
      final String sArg = aArgs[i];
      int nConsumed = 1;
      switch (sArg)
      {
        case "-h", "--help" -> ret.m_bHelp = true;
        case "--list" -> ret.m_bList = true;
        case "--alloc" -> ret.m_bAlloc = true;
        case "--memory" -> ret.m_bMemory = true;
        case "--verbose" -> ret.m_bVerbose = true;
        case "--api" ->
        {
          for (final String s : _list (_value (aArgs, i)))
          {
            final EParseApi eApi = EParseApi.getFromIDOrNull (s);
            if (eApi == null)
              throw new IllegalArgumentException ("Unknown API '" + s + "' - use sax, stax or dom");
            ret.m_aApis.add (eApi);
          }
          nConsumed = 2;
        }
        case "--impl" ->
        {
          for (final String s : _list (_value (aArgs, i)))
          {
            boolean bKnown = false;
            for (final ParseTarget aTarget : ParseTargets.getAll ())
              if (aTarget.impl ().equals (s))
                bKnown = true;
            if (!bKnown)
              throw new IllegalArgumentException ("Unknown implementation '" + s + "' - see --list");
            ret.m_aImpls.add (s);
          }
          nConsumed = 2;
        }
        case "--preset" ->
        {
          final String sValue = _value (aArgs, i);
          ret.m_ePreset = EPreset.getFromIDOrNull (sValue);
          if (ret.m_ePreset == null)
            throw new IllegalArgumentException ("Unknown preset '" + sValue + "' - use quick, default or thorough");
          nConsumed = 2;
        }
        case "--forks" ->
        {
          ret.m_aForks = _positive (sArg, _value (aArgs, i), 1);
          nConsumed = 2;
        }
        case "--warmup" ->
        {
          ret.m_aWarmupIterations = _positive (sArg, _value (aArgs, i), 0);
          nConsumed = 2;
        }
        case "--iterations" ->
        {
          ret.m_aIterations = _positive (sArg, _value (aArgs, i), 1);
          nConsumed = 2;
        }
        case "--time" ->
        {
          ret.m_aSecondsPerIteration = _positive (sArg, _value (aArgs, i), 1);
          nConsumed = 2;
        }
        case "--external" ->
        {
          final String sValue = _value (aArgs, i);
          switch (sValue)
          {
            case "on" -> ret.m_bBlockExternal = false;
            case "off" -> ret.m_bBlockExternal = true;
            default -> throw new IllegalArgumentException ("Option --external needs on or off, not '" + sValue + "'");
          }
          nConsumed = 2;
        }
        case "--jvm-args" ->
        {
          final String sValue = _value (aArgs, i).strip ();
          ret.m_aJvmArgs = sValue.isEmpty () ? List.of () : Arrays.asList (sValue.split ("\\s+"));
          nConsumed = 2;
        }
        case "--format" ->
        {
          for (final String s : _list (_value (aArgs, i)))
          {
            final EOutputFormat eFormat = EOutputFormat.getFromIDOrNull (s);
            if (eFormat == null)
              throw new IllegalArgumentException ("Unknown format '" + s + "' - use text, md, json or xml");
            ret.m_aFormats.add (eFormat);
          }
          nConsumed = 2;
        }
        case "-o", "--output" ->
        {
          ret.m_sOutput = _value (aArgs, i);
          nConsumed = 2;
        }
        default ->
        {
          if (sArg.startsWith ("-"))
            throw new IllegalArgumentException ("Unknown option '" + sArg + "' - see --help");
          ret.m_aPaths.add (sArg);
        }
      }
      i += nConsumed;
    }
    if (ret.m_aFormats.isEmpty ())
      ret.m_aFormats.add (EOutputFormat.TEXT);
    if (!ret.m_bHelp && !ret.m_bList && ret.m_aPaths.isEmpty ())
      throw new IllegalArgumentException ("No file or directory given - see --help");
    return ret;
  }

  @NonNull
  public List <String> getPaths ()
  {
    return m_aPaths;
  }

  public boolean isHelp ()
  {
    return m_bHelp;
  }

  public boolean isList ()
  {
    return m_bList;
  }

  /**
   * @param aTarget
   *        A target
   * @return <code>true</code> if the target is selected by --api and --impl
   */
  public boolean isSelected (@NonNull final ParseTarget aTarget)
  {
    return (m_aApis.isEmpty () || m_aApis.contains (aTarget.api ())) && (m_aImpls.isEmpty () || m_aImpls.contains (aTarget.impl ()));
  }

  /**
   * @return <code>true</code> if --impl was given (then unavailable targets are reported)
   */
  public boolean isImplExplicit ()
  {
    return !m_aImpls.isEmpty ();
  }

  @NonNull
  public EPreset getPreset ()
  {
    return m_ePreset;
  }

  public int getForks ()
  {
    return m_aForks != null ? m_aForks.intValue () : m_ePreset.getForks ();
  }

  public int getWarmupIterations ()
  {
    return m_aWarmupIterations != null ? m_aWarmupIterations.intValue () : m_ePreset.getWarmupIterations ();
  }

  public int getIterations ()
  {
    return m_aIterations != null ? m_aIterations.intValue () : m_ePreset.getIterations ();
  }

  public int getSecondsPerIteration ()
  {
    return m_aSecondsPerIteration != null ? m_aSecondsPerIteration.intValue () : m_ePreset.getSecondsPerIteration ();
  }

  public boolean isAlloc ()
  {
    return m_bAlloc;
  }

  public boolean isMemory ()
  {
    return m_bMemory;
  }

  public boolean isBlockExternal ()
  {
    return m_bBlockExternal;
  }

  @NonNull
  public List <String> getJvmArgs ()
  {
    return m_aJvmArgs;
  }

  public boolean isVerbose ()
  {
    return m_bVerbose;
  }

  @NonNull
  public Set <EOutputFormat> getFormats ()
  {
    return m_aFormats;
  }

  @Nullable
  public String getOutput ()
  {
    return m_sOutput;
  }
}
