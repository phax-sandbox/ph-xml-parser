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

import static com.helger.xmlparser.stax.StaxTestHelper.factories;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

import java.net.URI;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamReader;

import org.junit.Test;
import org.xml.sax.InputSource;

import com.helger.base.io.nonblocking.NonBlockingStringReader;

/**
 * Tests of {@link StaxEntityResolver}, the adapter of a StAX {@link javax.xml.stream.XMLResolver}
 * to the scanner.
 *
 * @author Philip Helger
 */
public final class StaxEntityResolverTest
{
  @Test
  public void testReaderResult () throws Exception
  {
    final NonBlockingStringReader aContent = new NonBlockingStringReader ("text");
    final StaxEntityResolver aResolver = new StaxEntityResolver ( (sPub, sSys, sBase, sNS) -> aContent);
    final InputSource aSrc = aResolver.resolveEntity ("e", "-//E//EN", "file:/dir/doc.xml", "e.txt");
    assertNotNull (aSrc);
    assertSame (aContent, aSrc.getCharacterStream ());
    // the absolute system ID, so that references relative to the entity work
    assertEquals ("file:/dir/e.txt", aSrc.getSystemId ());
    assertEquals ("-//E//EN", aSrc.getPublicId ());
  }

  @Test
  public void testUrlResult () throws Exception
  {
    final URL aURL = new URI ("file:/other/x.txt").toURL ();
    final StaxEntityResolver aResolver = new StaxEntityResolver ( (sPub, sSys, sBase, sNS) -> aURL);
    final InputSource aSrc = aResolver.resolveEntity ("e", null, "file:/dir/doc.xml", "e.txt");
    assertNotNull (aSrc);
    assertEquals ("file:/other/x.txt", aSrc.getSystemId ());
    assertNull (aSrc.getPublicId ());
  }

  @Test
  public void testTwoArgumentForm () throws Exception
  {
    final List <String> aCalls = new ArrayList <> ();
    final StaxEntityResolver aResolver = new StaxEntityResolver ( (sPub, sSys, sBase, sNS) -> {
      aCalls.add (sPub + "|" + sSys + "|" + sBase + "|" + sNS);
      return null;
    });
    // null is the default resolution
    assertNull (aResolver.resolveEntity ("-//P//EN", "file:/dir/e.txt"));
    assertEquals (List.of ("-//P//EN|file:/dir/e.txt|null|null"), aCalls);
    // StAX has no equivalent of an external subset for a document without DOCTYPE
    assertNull (aResolver.getExternalSubset ("a", "file:/dir/doc.xml"));
  }

  @Test
  public void testReaderResultThroughFactory () throws Exception
  {
    for (final XMLInputFactory aFactory : factories ())
    {
      aFactory.setXMLResolver ( (sPub, sSys, sBase, sNS) -> new NonBlockingStringReader ("from reader"));
      final XMLStreamReader aReader = aFactory.createXMLStreamReader ("file:/dir/doc.xml",
                                                                      new NonBlockingStringReader ("<!DOCTYPE a [<!ENTITY e SYSTEM 'e.xml'>]><a>&e;</a>"));
      // the DTD
      aReader.next ();
      aReader.nextTag ();
      assertEquals ("from reader", aReader.getElementText ());
      aReader.close ();
    }
  }
}
