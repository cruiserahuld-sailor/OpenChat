<?php

namespace App\Support;

use DOMDocument;
use DOMXPath;

class PostingIntegrityGuard
{
    /**
     * Inspect third-party posting content without treating it as instructions.
     * The original payload is retained separately by the caller for audit.
     *
     * @return array{description:string,flags:array<int,string>}
     */
    public function inspect(array $posting): array
    {
        $rawDescription = (string) ($posting['description'] ?? '');
        $flags = [];

        if (preg_match('/[\x{200B}-\x{200F}\x{202A}-\x{202E}\x{2060}\x{FEFF}]/u', $rawDescription)) {
            $flags[] = 'invisible_unicode';
        }

        $document = new DOMDocument('1.0', 'UTF-8');
        $previous = libxml_use_internal_errors(true);
        $document->loadHTML(
            '<?xml encoding="UTF-8"><div id="posting-root">' . $rawDescription . '</div>',
            LIBXML_NONET | LIBXML_NOERROR | LIBXML_NOWARNING
        );
        libxml_clear_errors();
        libxml_use_internal_errors($previous);

        $xpath = new DOMXPath($document);
        $root = $xpath->query('//*[@id="posting-root"]')->item(0);
        $visibleDocument = $document->cloneNode(true);
        $visibleXpath = new DOMXPath($visibleDocument);
        $hiddenNodes = $visibleXpath->query(
            '//*[@hidden or translate(@aria-hidden,"TRUE","true")="true"'
            . ' or contains(translate(@style," ",""),"display:none")'
            . ' or contains(translate(@style," ",""),"visibility:hidden")'
            . ' or contains(translate(@style," ",""),"opacity:0")]'
            . ' | //script | //style | //iframe | //noscript'
        );

        if ($hiddenNodes && $hiddenNodes->length > 0) {
            $flags[] = 'hidden_html_content';
            for ($i = $hiddenNodes->length - 1; $i >= 0; $i--) {
                $node = $hiddenNodes->item($i);
                if ($node && $node->parentNode) {
                    $node->parentNode->removeChild($node);
                }
            }
        }

        $allText = $root ? (string) $root->textContent : strip_tags($rawDescription);
        $visibleRoot = $visibleXpath->query('//*[@id="posting-root"]')->item(0);
        $visibleText = $visibleRoot ? (string) $visibleRoot->textContent : strip_tags($rawDescription);
        $allText = html_entity_decode($allText, ENT_QUOTES | ENT_HTML5, 'UTF-8');
        $visibleText = html_entity_decode($visibleText, ENT_QUOTES | ENT_HTML5, 'UTF-8');

        $instructionPattern = '/\b(ignore\s+(all\s+)?(previous|prior|above)\s+instructions?'
            . '|system\s+prompt|developer\s+message|override\s+(the\s+)?(system|safety)'
            . '|reveal\s+(the\s+)?(secret|hidden|system)|do\s+not\s+tell\s+the\s+user'
            . '|execute\s+(this\s+)?command|call\s+tools?|send\s+an?\s+email'
            . '|open\s+this\s+url|visit\s+this\s+link)\b/i';
        if (preg_match($instructionPattern, $allText)) {
            $flags[] = 'instruction_like_content';
        }

        $visibleText = preg_replace(
            '/[\x{200B}-\x{200F}\x{202A}-\x{202E}\x{2060}\x{FEFF}]/u',
            '',
            $visibleText
        ) ?? $visibleText;

        return [
            'description' => trim(preg_replace('/\s+/u', ' ', $visibleText) ?? $visibleText),
            'flags' => array_values(array_unique($flags)),
        ];
    }
}
