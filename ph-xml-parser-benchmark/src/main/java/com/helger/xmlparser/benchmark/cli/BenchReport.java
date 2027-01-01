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
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.xmlparser.benchmark.EParseApi;
import com.helger.xmlparser.benchmark.ParseCounts;
import com.helger.xmlparser.benchmark.ParseTargets.ParseTarget;

/**
 * The result of one run of the command line tool: the environment, the settings and per file the
 * result of every target. The writers ({@link IReportWriter}) only read it.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public final class BenchReport
{
  /** The outcome of one target on one file */
  public enum ETargetStatus
  {
    /** Measured */
    OK ("ok"),
    /** The parser failed on the file or the measurement failed */
    ERROR ("error"),
    /** The implementation is not on the class path */
    NOT_AVAILABLE ("not-available");

    private final String m_sID;

    ETargetStatus (@NonNull final String sID)
    {
      m_sID = sID;
    }

    @NonNull
    public String getID ()
    {
      return m_sID;
    }
  }

  /** The result of one target on one file */
  @NotThreadSafe
  public static final class TargetResult
  {
    private final ParseTarget m_aTarget;
    private final String m_sVersion;
    private ETargetStatus m_eStatus = ETargetStatus.OK;
    private String m_sMessage;
    private ParseCounts m_aCounts;
    private String m_sCountsReferenceID;
    private Double m_aTimeNs;
    private Double m_aErrorNs;
    private Double m_aAllocBytes;
    private Long m_aRetainedBytes;

    public TargetResult (@NonNull final ParseTarget aTarget, @NonNull final String sVersion)
    {
      m_aTarget = aTarget;
      m_sVersion = sVersion;
    }

    @NonNull
    public ParseTarget getTarget ()
    {
      return m_aTarget;
    }

    @NonNull
    public String getVersion ()
    {
      return m_sVersion;
    }

    @NonNull
    public ETargetStatus getStatus ()
    {
      return m_eStatus;
    }

    public boolean isOK ()
    {
      return m_eStatus == ETargetStatus.OK;
    }

    /**
     * @return The error message (status error) or the reason why the target was not run
     */
    @Nullable
    public String getMessage ()
    {
      return m_sMessage;
    }

    public void setStatus (@NonNull final ETargetStatus eStatus, @Nullable final String sMessage)
    {
      m_eStatus = eStatus;
      m_sMessage = sMessage;
    }

    /**
     * @return The counts of the check parse, <code>null</code> if it failed
     */
    @Nullable
    public ParseCounts getCounts ()
    {
      return m_aCounts;
    }

    public void setCounts (@Nullable final ParseCounts aCounts)
    {
      m_aCounts = aCounts;
    }

    /**
     * @return <code>true</code> if the counts differ from the reference of the same API (the counts
     *         most targets share)
     */
    public boolean isCountsMismatch ()
    {
      return m_sCountsReferenceID != null;
    }

    /**
     * @return The ID of the target whose counts differ from these, <code>null</code> if they are
     *         the same
     */
    @Nullable
    public String getCountsMismatchReferenceID ()
    {
      return m_sCountsReferenceID;
    }

    /**
     * @param sReferenceID
     *        The ID of the target whose counts differ from these, <code>null</code> if they are the
     *        same
     */
    public void setCountsMismatchReferenceID (@Nullable final String sReferenceID)
    {
      m_sCountsReferenceID = sReferenceID;
    }

    /**
     * @return Average time of one parse in nanoseconds, <code>null</code> if not measured
     */
    @Nullable
    public Double getTimeNs ()
    {
      return m_aTimeNs;
    }

    /**
     * @return Half width of the 99.9 % confidence interval in nanoseconds, <code>null</code> if not
     *         available (too few samples)
     */
    @Nullable
    public Double getErrorNs ()
    {
      return m_aErrorNs;
    }

    public void setTime (@Nullable final Double aTimeNs, @Nullable final Double aErrorNs)
    {
      m_aTimeNs = aTimeNs;
      m_aErrorNs = aErrorNs;
    }

    /**
     * @return Bytes allocated per parse (JMH GC profiler), <code>null</code> if not measured
     */
    @Nullable
    public Double getAllocBytes ()
    {
      return m_aAllocBytes;
    }

    public void setAllocBytes (@Nullable final Double aAllocBytes)
    {
      m_aAllocBytes = aAllocBytes;
    }

    /**
     * @return Retained heap of one parsed tree in bytes, <code>null</code> if not measured
     */
    @Nullable
    public Long getRetainedBytes ()
    {
      return m_aRetainedBytes;
    }

    public void setRetainedBytes (@Nullable final Long aRetainedBytes)
    {
      m_aRetainedBytes = aRetainedBytes;
    }
  }

  /** The results of one file */
  @NotThreadSafe
  public static final class FileResult
  {
    private final String m_sPath;
    private final long m_nSize;
    private final String m_sEncoding;
    private final Boolean m_aHasDoctype;
    private final List <TargetResult> m_aResults = new ArrayList <> ();

    public FileResult (@NonNull final String sPath,
                       final long nSize,
                       @Nullable final String sEncoding,
                       @Nullable final Boolean aHasDoctype)
    {
      m_sPath = sPath;
      m_nSize = nSize;
      m_sEncoding = sEncoding;
      m_aHasDoctype = aHasDoctype;
    }

    @NonNull
    public String getPath ()
    {
      return m_sPath;
    }

    public long getSize ()
    {
      return m_nSize;
    }

    /**
     * @return The detected encoding, <code>null</code> if unknown
     */
    @Nullable
    public String getEncoding ()
    {
      return m_sEncoding;
    }

    /**
     * @return Whether the document has a DOCTYPE, <code>null</code> if unknown
     */
    @Nullable
    public Boolean getHasDoctype ()
    {
      return m_aHasDoctype;
    }

    @NonNull
    public List <TargetResult> getResults ()
    {
      return m_aResults;
    }

    public void addResult (@NonNull final TargetResult aResult)
    {
      m_aResults.add (aResult);
    }

    /**
     * @param sTargetID
     *        "api:implementation"
     * @return The result of the target, <code>null</code> if not part of the run
     */
    @Nullable
    public TargetResult getResultOfTarget (@Nullable final String sTargetID)
    {
      for (final TargetResult aResult : m_aResults)
        if (aResult.getTarget ().getID ().equals (sTargetID))
          return aResult;
      return null;
    }

    /**
     * @param eApi
     *        The API
     * @return The fastest measured time of the API in nanoseconds, <code>null</code> if none
     */
    @Nullable
    public Double getFastestTimeNs (@NonNull final EParseApi eApi)
    {
      Double ret = null;
      for (final TargetResult aResult : m_aResults)
        if (aResult.getTarget ().api () == eApi && aResult.getTimeNs () != null)
          if (ret == null || aResult.getTimeNs ().doubleValue () < ret.doubleValue ())
            ret = aResult.getTimeNs ();
      return ret;
    }

    /**
     * @param eApi
     *        The API
     * @return The measured time of the JDK implementation of the API in nanoseconds,
     *         <code>null</code> if not measured
     */
    @Nullable
    public Double getJdkTimeNs (@NonNull final EParseApi eApi)
    {
      for (final TargetResult aResult : m_aResults)
        if (aResult.getTarget ().api () == eApi && aResult.getTarget ().impl ().equals ("jdk"))
          return aResult.getTimeNs ();
      return null;
    }

    /**
     * @param aResult
     *        A result of this file
     * @return Throughput in MiB per second, <code>null</code> if not measured
     */
    @Nullable
    public Double getMiBPerSecond (@NonNull final TargetResult aResult)
    {
      final Double aTimeNs = aResult.getTimeNs ();
      if (aTimeNs == null || aTimeNs.doubleValue () <= 0)
        return null;
      return Double.valueOf (m_nSize / (aTimeNs.doubleValue () / 1e9) / (1024.0 * 1024.0));
    }

    /**
     * @param aResult
     *        A result of this file
     * @param aReferenceNs
     *        The reference time. May be <code>null</code>.
     * @return Time of the result divided by the reference, <code>null</code> if either is missing
     */
    @Nullable
    public static Double getFactor (@NonNull final TargetResult aResult, @Nullable final Double aReferenceNs)
    {
      final Double aTimeNs = aResult.getTimeNs ();
      if (aTimeNs == null || aReferenceNs == null || aReferenceNs.doubleValue () <= 0)
        return null;
      return Double.valueOf (aTimeNs.doubleValue () / aReferenceNs.doubleValue ());
    }
  }

  private final Map <String, String> m_aEnvironment = new LinkedHashMap <> ();
  private final Map <String, String> m_aSettings = new LinkedHashMap <> ();
  private final List <FileResult> m_aFiles = new ArrayList <> ();

  /**
   * @return Tool, JVM and machine, in insertion order
   */
  @NonNull
  public Map <String, String> getEnvironment ()
  {
    return m_aEnvironment;
  }

  /**
   * @return The measurement settings, in insertion order
   */
  @NonNull
  public Map <String, String> getSettings ()
  {
    return m_aSettings;
  }

  @NonNull
  public List <FileResult> getFiles ()
  {
    return Collections.unmodifiableList (m_aFiles);
  }

  public void addFile (@NonNull final FileResult aFile)
  {
    m_aFiles.add (aFile);
  }

  /**
   * @return <code>true</code> if any target was measured with the GC profiler
   */
  public boolean hasAllocBytes ()
  {
    for (final FileResult aFile : m_aFiles)
      for (final TargetResult aResult : aFile.getResults ())
        if (aResult.getAllocBytes () != null)
          return true;
    return false;
  }

  /**
   * @return <code>true</code> if any target has a retained heap measurement
   */
  public boolean hasRetainedBytes ()
  {
    for (final FileResult aFile : m_aFiles)
      for (final TargetResult aResult : aFile.getResults ())
        if (aResult.getRetainedBytes () != null)
          return true;
    return false;
  }
}
