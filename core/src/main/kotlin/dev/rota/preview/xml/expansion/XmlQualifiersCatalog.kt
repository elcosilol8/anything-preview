package dev.rota.preview.xml.expansion

public object XmlQualifiers {
    public val all: List<XmlQualifierSpec> =
        XmlQualifiersChunk01.entries +
            XmlQualifiersChunk02.entries +
            XmlQualifiersChunk03.entries
}
