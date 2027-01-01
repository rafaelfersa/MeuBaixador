"""Complemento do yt-dlp usado pelo Meu Baixador: stories e publicações do Instagram com login.

Stories de Melhores Amigos entram na lista quando a sessão consegue vê-los.
Quem decide quais baixar é a pessoa, no app. Posts e reels de Melhores Amigos
continuam de fora.
"""
import json
import re

from yt_dlp.extractor.instagram import InstagramIE, InstagramStoryIE, _id_to_pk, _pk_to_id
from yt_dlp.utils import ExtractorError, determine_ext, str_or_none, url_or_none
from yt_dlp.utils.traversal import traverse_obj

_FOTOS = ('jpg', 'jpeg', 'png', 'webp', 'heic')


_ENDERECOS = ('https://www.instagram.com/api/v1', 'https://i.instagram.com/api/v1')
# Respostas em que insistir só prejudicaria a conta.
_PARAR = ('challenge', 'checkpoint', 'login_required', 'wait a few minutes')


class _PostsMeuBaixadorIE(InstagramIE, plugin_name='meubaixador'):
    """Reels e publicações com a sessão salva, sem baixar os restritos aos Melhores Amigos."""

    def _real_extract(self, url):
        if not self._get_cookies('https://www.instagram.com/').get('sessionid'):
            return super()._real_extract(url)
        codigo = self._match_valid_url(url).group('id')
        resposta = self._download_json(
            f'{_ENDERECOS[0]}/media/{_id_to_pk(codigo)}/info/', codigo, 'Consultando publicação',
            fatal=False, errnote=False, headers=self._api_headers, expected_status=lambda _: True)
        item = traverse_obj(resposta, ('items', 0, {dict}))
        # Sem a resposta não dá para saber o público, então não se tenta por outro caminho.
        if not item:
            raise ExtractorError(f'SEM_ACESSO {str(traverse_obj(resposta, "message") or "")[:80]}', expected=True)
        if item.get('audience') == 'besties':
            raise ExtractorError('MELHORES_AMIGOS', expected=True)
        return self._extract_product(item)
