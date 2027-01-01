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
package com.helger.xmlparser.stax;

import java.lang.ref.SoftReference;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLReporter;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.annotation.concurrent.ThreadSafe;
import com.helger.xmlparser.parser.XmlParserSettings;
import com.helger.xmlparser.parser.XmlScanner;

/**
 * The configuration of the stream readers of a factory, taken from the factory's properties: a
 * property change makes the factory create a new configuration, so that later changes do not
 * affect existing readers. The configuration itself is immutable; besides it keeps one idle scanner
 * per thread, so that a new reader reuses the buffers and symbol tables of the previous one instead
 * of allocating them again (which dominates the cost of small documents).
 *
 * @author Philip Helger
 */
@ThreadSafe
final class StaxReaderConfig
{
  /**
   * The idle scanner of one thread. Softly referenced, so that the garbage collector can take the
   * buffers (up to some 200 KB in the fast flavour) under memory pressure.
   */
  @NotThreadSafe ("one per thread, in a ThreadLocal")
  private static final class ScannerSlot
  {
    private SoftReference <XmlScanner> m_aRef;
    private boolean m_bAvailable;
  }

  private final ThreadLocal <ScannerSlot> m_aIdleScanner = ThreadLocal.withInitial (ScannerSlot::new);
  private final XmlParserSettings m_aSettings;
  private final boolean m_bCoalescing;
  private final boolean m_bReplacingEntityReferences;
  private final boolean m_bSupportDtd;
  private final boolean m_bReportCDataEvent;
  private final XMLReporter m_aReporter;

  /**
   * @param aSettings
   *        The scanner settings, already derived from the StAX properties. Not modified; the reader
   *        uses a copy.
   * @param bCoalescing
   *        StAX isCoalescing
   * @param bReplacingEntityReferences
   *        StAX isReplacingEntityReferences
   * @param bSupportDtd
   *        StAX supportDTD
   * @param bReportCDataEvent
   *        CDATA events instead of CHARACTERS (JDK property report-cdata-event)
   * @param aReporter
   *        StAX reporter. May be <code>null</code>.
   */
  StaxReaderConfig (@NonNull final XmlParserSettings aSettings,
                    final boolean bCoalescing,
                    final boolean bReplacingEntityReferences,
                    final boolean bSupportDtd,
                    final boolean bReportCDataEvent,
                    @Nullable final XMLReporter aReporter)
  {
    m_aSettings = aSettings.clone ();
    m_bCoalescing = bCoalescing;
    m_bReplacingEntityReferences = bReplacingEntityReferences;
    m_bSupportDtd = bSupportDtd;
    m_bReportCDataEvent = bReportCDataEvent;
    m_aReporter = aReporter;
  }

  /**
   * Takes the idle scanner of the current thread, if there is one. It was created with
   * {@link #getSettingsCopy()} of this configuration and has been reset.
   *
   * @return The scanner or <code>null</code> if there is none
   */
  @Nullable
  XmlScanner takeIdleScanner ()
  {
    final ScannerSlot aSlot = m_aIdleScanner.get ();
    if (!aSlot.m_bAvailable)
      return null;
    aSlot.m_bAvailable = false;
    // null if it was collected
    return aSlot.m_aRef.get ();
  }

  /**
   * Gives a scanner that is no longer used back as the idle scanner of the current thread.
   *
   * @param aScanner
   *        A reset scanner created with {@link #getSettingsCopy()} of this configuration. May not be
   *        <code>null</code>.
   */
  void putIdleScanner (@NonNull final XmlScanner aScanner)
  {
    final ScannerSlot aSlot = m_aIdleScanner.get ();
    // no new reference object when the same scanner comes back (the usual case)
    if (aSlot.m_aRef == null || aSlot.m_aRef.get () != aScanner)
      aSlot.m_aRef = new SoftReference <> (aScanner);
    aSlot.m_bAvailable = true;
  }

  /**
   * @return A new copy of the scanner settings
   */
  @NonNull
  XmlParserSettings getSettingsCopy ()
  {
    return m_aSettings.clone ();
  }

  boolean isNamespaceAware ()
  {
    return m_aSettings.isNamespaceAware ();
  }

  boolean isValidating ()
  {
    return m_aSettings.isValidating ();
  }

  boolean isCoalescing ()
  {
    return m_bCoalescing;
  }

  boolean isReplacingEntityReferences ()
  {
    return m_bReplacingEntityReferences;
  }

  boolean isSupportDtd ()
  {
    return m_bSupportDtd;
  }

  boolean isReportCDataEvent ()
  {
    return m_bReportCDataEvent;
  }

  @Nullable
  XMLReporter getReporter ()
  {
    return m_aReporter;
  }

  /**
   * @param sName
   *        A StAX property name. May not be <code>null</code>.
   * @return The value of a standard property as the reader sees it, or <code>null</code> if it is
   *         none of them
   */
  @Nullable
  Object getStandardProperty (@NonNull final String sName)
  {
    return switch (sName)
    {
      case XMLInputFactory.IS_NAMESPACE_AWARE -> Boolean.valueOf (isNamespaceAware ());
      case XMLInputFactory.IS_VALIDATING -> Boolean.valueOf (isValidating ());
      case XMLInputFactory.IS_COALESCING -> Boolean.valueOf (m_bCoalescing);
      case XMLInputFactory.IS_REPLACING_ENTITY_REFERENCES -> Boolean.valueOf (m_bReplacingEntityReferences);
      case XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES -> Boolean.valueOf (m_aSettings.isExternalGeneralEntities ());
      case XMLInputFactory.SUPPORT_DTD -> Boolean.valueOf (m_bSupportDtd);
      case XMLInputFactory.REPORTER -> m_aReporter;
      default -> null;
    };
  }
}
