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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

import com.helger.xmlparser.benchmark.ParseTargets.IParseWorker;
import com.helger.xmlparser.benchmark.ParseTargets.ParseTarget;

/**
 * Every available target parses the sample documents, and all targets see the same document (the
 * counts are what the command line tool compares).
 *
 * @author Philip Helger
 */
public final class ParseTargetsTest
{
  private static final String MIXED = "<?xml version='1.0'?>\n" +
                                      "<!DOCTYPE r [<!ENTITY e 'entity text'><!ATTLIST b d CDATA 'def'>]>\n" +
                                      "<r xmlns='urn:a' xmlns:p='urn:p'>\n" +
                                      "  <!-- comment --><?pi data?>\n" +
                                      "  <a p:x='1' y='2'>text &amp; &e; <![CDATA[cdata <x>]]></a>\n" +
                                      "  <b/>\n" +
                                      "</r>\n";

  /**
   * @param aBytes
   *        The document
   * @param eApi
   *        The API to compare, <code>null</code> to compare all targets of all APIs
   * @param aExcluded
   *        Target IDs that see a different document
   */
  private static void _assertSameCounts (final byte [] aBytes, final EParseApi eApi, final List <String> aExcluded) throws Exception
  {
    ParseCounts aReference = null;
    String sReferenceID = null;
    for (final ParseTarget aTarget : ParseTargets.getAll ())
      if (aTarget.isAvailable () && (eApi == null || aTarget.api () == eApi) && !aExcluded.contains (aTarget.getID ()))
        for (final boolean bBlockExternal : new boolean [] { true, false })
        {
          final IParseWorker aWorker = aTarget.createWorker (bBlockExternal);
          aWorker.parse (aBytes, null);
          final ParseCounts aCounts = aWorker.getCounts ();
          if (aReference == null)
          {
            aReference = aCounts.getClone ();
            sReferenceID = aTarget.getID ();
          }
          else
            assertTrue (aTarget.getID () + " counted " + aCounts + " but " + sReferenceID + " counted " + aReference,
                        aCounts.isSameCounts (aReference));
          // reused worker: same counts again
          aWorker.parse (aBytes, null);
          assertTrue (aTarget.getID (), aWorker.getCounts ().isSameCounts (aReference));
        }
  }

  @Test
  public void testIDsAreUnique ()
  {
    final List <String> aIDs = new ArrayList <> ();
    for (final ParseTarget aTarget : ParseTargets.getAll ())
    {
      assertTrue (aTarget.getID (), !aIDs.contains (aTarget.getID ()));
      aIDs.add (aTarget.getID ());
      assertEquals (aTarget, ParseTargets.getFromIDOrNull (aTarget.getID ()));
      if (aTarget.isAvailable ())
        assertNotNull (aTarget.getLibraryVersion ());
    }
  }

  @Test
  public void testVersionsAreKnown ()
  {
    for (final ParseTarget aTarget : ParseTargets.getAll ())
      if (aTarget.isAvailable ())
        assertTrue (aTarget.getID (), !aTarget.getLibraryVersion ().equals ("unknown"));
  }

  @Test
  public void testInvoice () throws Exception
  {
    final byte [] aBytes = BenchData.invoice ().getBytes (StandardCharsets.UTF_8);
    // no DTD: the same counts for every API
    _assertSameCounts (aBytes, null, List.of ());
    final IParseWorker aWorker = ParseTargets.getFromIDOrNull ("sax:jdk").createWorker (true);
    aWorker.parse (aBytes, null);
    assertTrue (aWorker.getCounts ().getElements () > 10);
    assertTrue (aWorker.getCounts ().getAttributes () > 0);
    assertTrue (aWorker.getCounts ().getTextChars () > 0);
  }

  @Test
  public void testMixedContent () throws Exception
  {
    final byte [] aBytes = MIXED.getBytes (StandardCharsets.UTF_8);
    // Compared per API, like the command line tool. Excluded: no DTD processing or no general
    // entity support (mxparser, aalto, celerxml); Woodstox SAX reports internal entities with
    // skippedEntity instead of their text; the JDK StAX reader does not report DTD default attributes
    _assertSameCounts (aBytes, EParseApi.SAX, List.of ("sax:mxparser", "sax:aalto", "sax:celerxml", "sax:woodstox"));
    _assertSameCounts (aBytes, EParseApi.STAX, List.of ("stax:aalto", "stax:jdk"));
    _assertSameCounts (aBytes, EParseApi.DOM, List.of ());
    final IParseWorker aWorker = ParseTargets.getFromIDOrNull ("dom:ph-xml-parser-fast").createWorker (true);
    aWorker.parse (aBytes, null);
    final ParseCounts aCounts = aWorker.getCounts ();
    assertEquals (3, aCounts.getElements ());
    // p:x, y and the default attribute d; no namespace declarations
    assertEquals (3, aCounts.getAttributes ());
  }
}
