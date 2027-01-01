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

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamReader;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.profile.GCProfiler;
import org.openjdk.jmh.results.Result;
import org.openjdk.jmh.results.RunResult;
import org.openjdk.jmh.runner.Runner;
import org.openjdk.jmh.runner.format.OutputFormatFactory;
import org.openjdk.jmh.runner.options.ChainedOptionsBuilder;
import org.openjdk.jmh.runner.options.OptionsBuilder;
import org.openjdk.jmh.runner.options.TimeValue;
import org.openjdk.jmh.runner.options.VerboseMode;

import com.helger.annotation.concurrent.Immutable;
import com.helger.xmlparser.CXmlParserVersion;
import com.helger.xmlparser.benchmark.EParseApi;
import com.helger.xmlparser.benchmark.ParseTargets;
import com.helger.xmlparser.benchmark.ParseTargets.IParseWorker;
import com.helger.xmlparser.benchmark.ParseTargets.ParseTarget;
import com.helger.xmlparser.benchmark.UserFileBenchmark;
import com.helger.xmlparser.benchmark.cli.BenchReport.ETargetStatus;
import com.helger.xmlparser.benchmark.cli.BenchReport.FileResult;
import com.helger.xmlparser.benchmark.cli.BenchReport.TargetResult;
import com.helger.xmlparser.stax.PhXmlFastXMLInputFactory;

/**
 * The command line tool: benchmarks every selected parser (SAX, StAX, DOM) on the XML files of the
 * user and writes a report as text, Markdown, JSON or XML. See {@link BenchOptions#USAGE}. Progress
 * goes to stderr, the report to stdout or the output file.
 * <p>
 * Steps per file: detect the encoding and DOCTYPE, parse once with every target in this JVM (errors
 * are reported and failing targets are not measured; counts that differ from the majority of the
 * same API are reported as a mismatch), then one JMH run of {@link UserFileBenchmark} per target
 * (forked JVMs), and optionally the retained heap in another JVM ({@link RetainedHeapMain}).
 *
 * @author Philip Helger
 */
@Immutable
public final class BenchMain
{
  private static final String GC_ALLOC_KEY = "gc.alloc.rate.norm";
  private static final int EXIT_USAGE = 2;
  private static final int EXIT_FAILURE = 1;

  private BenchMain ()
  {}

  private static void _progress (@NonNull final String s)
  {
    System.err.println (s);
  }

  @NonNull
  private static String _getExceptionMessage (@NonNull final Throwable t)
  {
    // the innermost cause says most (e.g. a SAXParseException inside a RunnerException)
    Throwable aCur = t;
    while (aCur.getCause () != null && aCur.getCause () != aCur)
      aCur = aCur.getCause ();
    final String sMsg = aCur.getMessage ();
    return aCur.getClass ().getSimpleName () + (sMsg == null ? "" : ": " + sMsg);
  }

  @NonNull
  private static List <Path> _collectFiles (@NonNull final List <String> aPaths) throws IOException
  {
    final List <Path> ret = new ArrayList <> ();
    for (final String sPath : aPaths)
    {
      final Path aPath = Path.of (sPath).toAbsolutePath ().normalize ();
      if (Files.isDirectory (aPath))
      {
        try (final Stream <Path> aStream = Files.walk (aPath))
        {
          aStream.filter (Files::isRegularFile)
                 .filter (p -> p.getFileName ().toString ().toLowerCase (Locale.ROOT).endsWith (".xml"))
                 .sorted ()
                 .forEach (ret::add);
        }
      }
      else
        if (Files.isRegularFile (aPath))
          ret.add (aPath);
        else
          throw new IllegalArgumentException ("No such file or directory: " + sPath);
    }
    if (ret.isEmpty ())
      throw new IllegalArgumentException ("No XML files found in " + aPaths);
    return ret;
  }

  /**
   * Reads the prolog with the ph-xml-parser StAX reader: encoding and DOCTYPE.
   */
  @NonNull
  private static FileResult _createFileResult (@NonNull final Path aPath, final byte @NonNull [] aBytes)
  {
    String sEncoding = null;
    Boolean aHasDoctype = null;
    try
    {
      final XMLInputFactory aFactory = new PhXmlFastXMLInputFactory ();
      // only the prolog is read: no need for external content
      aFactory.setXMLResolver ((sPublicID, sSystemID, sBaseURI, sNamespace) -> new ByteArrayInputStream (new byte [0]));
      final XMLStreamReader aReader = aFactory.createXMLStreamReader (aPath.toUri ().toString (),
                                                                      new ByteArrayInputStream (aBytes));
      try
      {
        boolean bDoctype = false;
        while (aReader.hasNext ())
        {
          final int nEvent = aReader.next ();
          if (nEvent == XMLStreamConstants.DTD)
            bDoctype = true;
          if (nEvent == XMLStreamConstants.START_ELEMENT)
            break;
        }
        sEncoding = aReader.getEncoding ();
        aHasDoctype = Boolean.valueOf (bDoctype);
      }
      finally
      {
        aReader.close ();
      }
    }
    catch (final Exception ex)
    {
      // not well-formed: the check parse of each target reports it
    }
    return new FileResult (aPath.toString (), aBytes.length, sEncoding, aHasDoctype);
  }

  /**
   * Parses once with every target; marks failures and differing counts.
   */
  private static void _checkTargets (@NonNull final FileResult aFile,
                                     final byte @NonNull [] aBytes,
                                     @NonNull final String sSystemID,
                                     final boolean bBlockExternal)
  {
    for (final TargetResult aResult : aFile.getResults ())
      if (aResult.isOK ())
      {
        try
        {
          final IParseWorker aWorker = aResult.getTarget ().createWorker (bBlockExternal);
          aWorker.parse (aBytes, sSystemID);
          aResult.setCounts (aWorker.getCounts ().getClone ());
        }
        catch (final Exception | Error ex)
        {
          // a parser bug (e.g. StackOverflowError) must not stop the run
          aResult.setStatus (ETargetStatus.ERROR, _getExceptionMessage (ex));
        }
      }

    // Compare the counts within each API. The reference is the result whose counts most targets
    // share; on a tie the JDK, else the first one
    for (final EParseApi eApi : EParseApi.values ())
    {
      TargetResult aReference = null;
      int nReferenceVotes = 0;
      for (final TargetResult aCandidate : aFile.getResults ())
        if (aCandidate.getTarget ().api () == eApi && aCandidate.getCounts () != null)
        {
          int nVotes = 0;
          for (final TargetResult aResult : aFile.getResults ())
            if (aResult.getTarget ().api () == eApi &&
                aResult.getCounts () != null &&
                aResult.getCounts ().isSameCounts (aCandidate.getCounts ()))
              nVotes++;
          if (nVotes > nReferenceVotes || (nVotes == nReferenceVotes && aCandidate.getTarget ().impl ().equals ("jdk")))
          {
            aReference = aCandidate;
            nReferenceVotes = nVotes;
          }
        }
      if (aReference != null)
        for (final TargetResult aResult : aFile.getResults ())
          if (aResult.getTarget ().api () == eApi &&
              aResult.getCounts () != null &&
              aResult != aReference &&
              !aResult.getCounts ().isSameCounts (aReference.getCounts ()))
            aResult.setCountsMismatchReferenceID (aReference.getTarget ().getID ());
    }
  }

  private static void _measure (@NonNull final BenchOptions aOptions,
                                @NonNull final Path aPath,
                                @NonNull final TargetResult aResult)
  {
    final ChainedOptionsBuilder aOB = new OptionsBuilder ().include ("^" +
                                                                     Pattern.quote (UserFileBenchmark.class.getName ()) +
                                                                     "\\.parse$")
                                                           .param ("target", aResult.getTarget ().getID ())
                                                           .param ("file", aPath.toString ())
                                                           .param ("blockExternal",
                                                                   Boolean.toString (aOptions.isBlockExternal ()))
                                                           .mode (Mode.AverageTime)
                                                           .timeUnit (TimeUnit.NANOSECONDS)
                                                           .forks (aOptions.getForks ())
                                                           .warmupIterations (aOptions.getWarmupIterations ())
                                                           .warmupTime (TimeValue.seconds (aOptions.getSecondsPerIteration ()))
                                                           .measurementIterations (aOptions.getIterations ())
                                                           .measurementTime (TimeValue.seconds (aOptions.getSecondsPerIteration ()))
                                                           .jvmArgs (aOptions.getJvmArgs ().toArray (new String [0]))
                                                           .shouldFailOnError (true);
    if (aOptions.isAlloc ())
      aOB.addProfiler (GCProfiler.class);
    final VerboseMode eVerbose = aOptions.isVerbose () ? VerboseMode.NORMAL : VerboseMode.SILENT;
    aOB.verbosity (eVerbose);
    try
    {
      final RunResult aRunResult = new Runner (aOB.build (),
                                               OutputFormatFactory.createFormatInstance (System.err, eVerbose))
                                                                                                               .runSingle ();
      final Result <?> aPrimary = aRunResult.getPrimaryResult ();
      final double dError = aPrimary.getScoreError ();
      aResult.setTime (Double.valueOf (aPrimary.getScore ()), Double.isNaN (dError) ? null : Double.valueOf (dError));
      final Result <?> aAlloc = aRunResult.getSecondaryResults ().get (GC_ALLOC_KEY);
      if (aAlloc != null && !Double.isNaN (aAlloc.getScore ()))
        aResult.setAllocBytes (Double.valueOf (aAlloc.getScore ()));
    }
    catch (final Exception ex)
    {
      aResult.setStatus (ETargetStatus.ERROR, "Measurement failed: " + _getExceptionMessage (ex));
    }
  }

  private static void _measureRetainedHeap (@NonNull final BenchOptions aOptions,
                                            @NonNull final Path aPath,
                                            @NonNull final TargetResult aResult)
  {
    final List <String> aCmd = new ArrayList <> ();
    aCmd.add (Path.of (System.getProperty ("java.home"), "bin", "java").toString ());
    aCmd.addAll (aOptions.getJvmArgs ());
    aCmd.add ("-cp");
    aCmd.add (System.getProperty ("java.class.path"));
    aCmd.add (RetainedHeapMain.class.getName ());
    aCmd.add (aResult.getTarget ().getID ());
    aCmd.add (aPath.toString ());
    aCmd.add (Boolean.toString (aOptions.isBlockExternal ()));
    try
    {
      final Process aProcess = new ProcessBuilder (aCmd).redirectError (ProcessBuilder.Redirect.INHERIT).start ();
      final String sOut;
      try (final InputStream aIS = aProcess.getInputStream ())
      {
        sOut = new String (aIS.readAllBytes (), StandardCharsets.UTF_8).strip ();
      }
      final int nExit = aProcess.waitFor ();
      if (nExit != 0)
        _progress ("  retained heap of " + aResult.getTarget ().getID () + " failed (exit code " + nExit + ")");
      else
        aResult.setRetainedBytes (Long.valueOf (Long.parseLong (sOut)));
    }
    catch (final IOException | NumberFormatException ex)
    {
      _progress ("  retained heap of " + aResult.getTarget ().getID () + " failed: " + _getExceptionMessage (ex));
    }
    catch (final InterruptedException ex)
    {
      Thread.currentThread ().interrupt ();
    }
  }

  private static void _fillEnvironment (@NonNull final Map <String, String> aEnv)
  {
    aEnv.put ("Tool",
              "ph-xml-parser-bench " +
                      CXmlParserVersion.BUILD_VERSION +
                      " (built " +
                      CXmlParserVersion.BUILD_TIMESTAMP +
                      ")");
    aEnv.put ("Date", Instant.now ().truncatedTo (ChronoUnit.SECONDS).toString ());
    aEnv.put ("Java", System.getProperty ("java.vendor") + " " + Runtime.version().toString());
    aEnv.put ("JVM", System.getProperty ("java.vm.name") + " " + System.getProperty ("java.vm.version"));
    aEnv.put ("OS",
              System.getProperty ("os.name") +
                    " " +
                    System.getProperty ("os.version") +
                    " (" +
                    System.getProperty ("os.arch") +
                    ")");
    aEnv.put ("CPUs", Integer.toString (Runtime.getRuntime ().availableProcessors ()));
    aEnv.put ("JMH", ParseTargets.getMavenVersion ("org.openjdk.jmh:jmh-core", "org.openjdk.jmh.runner.Runner"));
  }

  private static void _fillSettings (@NonNull final BenchOptions aOptions,
                                     @NonNull final List <String> aUnavailable,
                                     @NonNull final Map <String, String> aSettings)
  {
    aSettings.put ("Preset", aOptions.getPreset ().getID ());
    aSettings.put ("Forks", Integer.toString (aOptions.getForks ()));
    aSettings.put ("Warm-up iterations", Integer.toString (aOptions.getWarmupIterations ()));
    aSettings.put ("Measurement iterations", Integer.toString (aOptions.getIterations ()));
    aSettings.put ("Iteration time", aOptions.getSecondsPerIteration () + " s");
    aSettings.put ("JVM arguments", String.join (" ", aOptions.getJvmArgs ()));
    aSettings.put ("External DTDs and entities",
                   aOptions.isBlockExternal () ? "off (resolved to empty content)"
                                               : "on (default behaviour of each parser)");
    aSettings.put ("Allocation profiler", aOptions.isAlloc () ? "on" : "off");
    aSettings.put ("Retained heap", aOptions.isMemory () ? "on" : "off");
    aSettings.put ("Parse settings",
                   "namespace aware, not validating; StAX not coalescing, entity references replaced");
    aSettings.put ("Workload",
                   "SAX/StAX: read every element name, attribute and text length; DOM: build plus a full traversal");
    if (!aUnavailable.isEmpty ())
      aSettings.put ("Not on the class path", String.join (", ", aUnavailable));
  }

  @NonNull
  private static String _getDuration (final long nSeconds)
  {
    if (nSeconds < 120)
      return nSeconds + " s";
    return (nSeconds + 30) / 60 + " min";
  }

  private static void _writeReport (@NonNull final BenchOptions aOptions,
                                    @NonNull final BenchReport aReport) throws IOException
  {
    final String sOutput = aOptions.getOutput ();
    if (sOutput == null)
    {
      final Writer aWriter = new OutputStreamWriter (System.out, StandardCharsets.UTF_8);
      boolean bFirst = true;
      for (final EOutputFormat eFormat : aOptions.getFormats ())
      {
        if (!bFirst)
          aWriter.write ('\n');
        bFirst = false;
        eFormat.createWriter ().write (aReport, aWriter);
      }
      aWriter.flush ();
      return;
    }
    final boolean bSeveral = aOptions.getFormats ().size () > 1;
    for (final EOutputFormat eFormat : aOptions.getFormats ())
    {
      final Path aPath = Path.of (bSeveral ? sOutput + "." + eFormat.getFileExtension () : sOutput).toAbsolutePath ();
      if (aPath.getParent () != null)
        Files.createDirectories (aPath.getParent ());
      try (final Writer aWriter = Files.newBufferedWriter (aPath, StandardCharsets.UTF_8))
      {
        eFormat.createWriter ().write (aReport, aWriter);
      }
      _progress ("Wrote " + aPath);
    }
  }

  private static void _list ()
  {
    final StringBuilder aSB = new StringBuilder ();
    aSB.append ("Targets (api:implementation)\n");
    for (final ParseTarget aTarget : ParseTargets.getAll ())
    {
      final boolean bAvailable = aTarget.isAvailable ();
      aSB.append ("  ").append (aTarget.getID ());
      aSB.append (" ".repeat (Math.max (1, 30 - aTarget.getID ().length ())));
      aSB.append (bAvailable ? aTarget.getLibraryVersion () : "not available");
      if (aTarget.note () != null)
        aSB.append ("  (").append (aTarget.note ()).append (')');
      aSB.append ('\n');
    }
    System.out.print (aSB);
  }

  /**
   * Runs the tool.
   *
   * @param aOptions
   *        The parsed options
   * @return The report, <code>null</code> for --list and --help
   * @throws IOException
   *         if a file cannot be read
   */
  @Nullable
  public static BenchReport run (@NonNull final BenchOptions aOptions) throws IOException
  {
    if (aOptions.isHelp ())
    {
      System.out.print (BenchOptions.USAGE);
      return null;
    }
    if (aOptions.isList ())
    {
      _list ();
      return null;
    }

    final List <Path> aFiles = _collectFiles (aOptions.getPaths ());
    final List <ParseTarget> aTargets = new ArrayList <> ();
    final List <String> aUnavailable = new ArrayList <> ();
    for (final ParseTarget aTarget : ParseTargets.getAll ())
      if (aOptions.isSelected (aTarget))
      {
        if (aTarget.isAvailable () || aOptions.isImplExplicit ())
          aTargets.add (aTarget);
        if (!aTarget.isAvailable ())
          aUnavailable.add (aTarget.getID ());
      }
    if (aTargets.isEmpty ())
      throw new IllegalArgumentException ("No target selected - see --list");
    if (!aUnavailable.isEmpty ())
      _progress ("Not on the class path: " + String.join (", ", aUnavailable));

    final BenchReport aReport = new BenchReport ();
    _fillEnvironment (aReport.getEnvironment ());
    _fillSettings (aOptions, aUnavailable, aReport.getSettings ());

    // Check every target on every file first, so that the estimate counts only what runs
    int nRuns = 0;
    for (final Path aPath : aFiles)
    {
      _progress ("Checking " + aPath);
      final byte [] aBytes = Files.readAllBytes (aPath);
      final FileResult aFile = _createFileResult (aPath, aBytes);
      for (final ParseTarget aTarget : aTargets)
      {
        final TargetResult aResult = new TargetResult (aTarget,
                                                       aTarget.isAvailable () ? aTarget.getLibraryVersion () : "-");
        if (!aTarget.isAvailable ())
          aResult.setStatus (ETargetStatus.NOT_AVAILABLE, "Not on the class path");
        aFile.addResult (aResult);
      }
      _checkTargets (aFile, aBytes, aPath.toUri ().toString (), aOptions.isBlockExternal ());
      for (final TargetResult aResult : aFile.getResults ())
        if (aResult.isOK ())
          nRuns++;
        else
          if (aResult.getStatus () == ETargetStatus.ERROR)
            _progress ("  " + aResult.getTarget ().getID () + ": " + ReportFormat.shortMessage (aResult.getMessage ()));
      aReport.addFile (aFile);
    }

    // about 2 s per fork for JVM start and setup
    final long nSecondsPerRun = aOptions.getForks () *
                                ((long) (aOptions.getWarmupIterations () + aOptions.getIterations ()) *
                                 aOptions.getSecondsPerIteration () +
                                 2);
    _progress ("Running " + nRuns + " measurements, estimated " + _getDuration (nRuns * nSecondsPerRun));

    int nRun = 0;
    for (final FileResult aFile : aReport.getFiles ())
    {
      final Path aPath = Path.of (aFile.getPath ());
      for (final TargetResult aResult : aFile.getResults ())
        if (aResult.isOK ())
        {
          nRun++;
          _measure (aOptions, aPath, aResult);
          final StringBuilder aLine = new StringBuilder ();
          aLine.append ('[').append (nRun).append ('/').append (nRuns).append ("] ");
          aLine.append (aPath.getFileName ()).append (' ').append (aResult.getTarget ().getID ()).append (": ");
          if (aResult.isOK ())
            aLine.append (ReportFormat.time (aResult.getTimeNs ())).append (' ').append (ReportFormat.error (aResult));
          else
            aLine.append (ReportFormat.shortMessage (aResult.getMessage ()));
          _progress (aLine.toString ());
          if (aOptions.isMemory () && aResult.isOK () && aResult.getTarget ().api () == EParseApi.DOM)
            _measureRetainedHeap (aOptions, aPath, aResult);
        }
    }
    return aReport;
  }

  public static void main (final String [] aArgs)
  {
    final BenchOptions aOptions;
    try
    {
      aOptions = BenchOptions.parse (aArgs);
    }
    catch (final IllegalArgumentException ex)
    {
      System.err.println (ex.getMessage ());
      System.exit (EXIT_USAGE);
      return;
    }
    try
    {
      final BenchReport aReport = run (aOptions);
      if (aReport != null)
        _writeReport (aOptions, aReport);
    }
    catch (final IllegalArgumentException ex)
    {
      System.err.println (ex.getMessage ());
      System.exit (EXIT_USAGE);
    }
    catch (final IOException ex)
    {
      System.err.println (_getExceptionMessage (ex));
      System.exit (EXIT_FAILURE);
    }
  }
}
