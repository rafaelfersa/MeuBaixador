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
        if not item:
            raise ExtractorError(f'SEM_ACESSO {str(traverse_obj(resposta, "message") or "")[:80]}', expected=True)
        if item.get('audience') == 'besties':
            raise ExtractorError('MELHORES_AMIGOS', expected=True)
        return self._extract_product(item)


class _StoriesMeuBaixadorIE(InstagramStoryIE, plugin_name='meubaixador'):
    def _real_extract(self, url):
        usuario, story_id = self._match_valid_url(url).group('user', 'id')
        if usuario == 'highlights':
            return super()._real_extract(url)
        self._motivos = []

        item = self._consultar(
            'story', f'/media/{story_id}/info/', story_id, ('items', 0, {dict})) if story_id else None
        if item and not self._mesmo_usuario(item.get('user'), usuario):
            self._motivos.append('story: de outro usuário')
            item = None
        so_este = story_id and not self._yes_playlist(usuario, story_id)
        if item and so_este:
            return self._montar(self._completar(item), item['user'])

        dono = (item or {}).get('user') or self._consultar(
            'perfil', f'/users/web_profile_info/?username={usuario}', usuario, ('data', 'user', {dict}))
        if not self._mesmo_usuario(dono, usuario):
            dono = self._dono_pela_pagina(url, usuario)
        dono_id = traverse_obj(dono, ('pk', {str_or_none}), ('id', {str_or_none}))
        if not dono_id:
            self._falhar('dono não identificado')

        itens = self._listar(url, usuario, dono_id, story_id or usuario)
        if not itens:
            if not item:
                self._falhar()
            self.report_warning('MOTIVO ' + ' | '.join(self._motivos))
            itens = [item]
        entradas = [e for e in (self._montar(self._completar(i), dono) for i in itens) if e]
        if so_este:
            return next((e for e in entradas if e['id'] == _pk_to_id(story_id)), None)
        return self.playlist_result(entradas, playlist_id=story_id or usuario, playlist_title=f'Story by {usuario}')

    def _listar(self, url, usuario, dono_id, video_id):
        def do_dono(chave, valor):
            return str(traverse_obj(valor, ('user', 'pk'), ('user', 'id'), 'id') or chave) == dono_id
        itens = ('items', lambda _, v: v['pk'])
        return (
            self._consultar('stories', f'/feed/user/{dono_id}/story/', video_id, ('reel', *itens))
            or self._consultar('lista', f'/feed/reels_media/?reel_ids={dono_id}', video_id, (
                ((('reels', {dict.items}, lambda _, v: do_dono(*v), 1)), ('reels_media', do_dono)), *itens))
            or self._lista_pela_pagina(url, usuario, do_dono, itens))

    def _lista_pela_pagina(self, url, usuario, do_dono, itens):
        pagina = self._download_webpage(url, usuario, 'Lendo a página dos stories', fatal=False, errnote=False) or ''
        for dados in self._trechos(pagina, r'"xdt_api__v1__feed__reels_media(?:__connection)?":\s*(?={)'):
            achados = traverse_obj(dados, ((('reels_media', do_dono), ('edges', ..., 'node', {
                lambda n: n if do_dono(None, n) else None})), *itens))
            if achados:
                return achados
        self._motivos.append(f'página: {"sem lista" if pagina else "sem resposta"}')

    @staticmethod
    def _trechos(pagina, marca):
        for achado in re.finditer(marca, pagina):
            try:
                yield json.JSONDecoder().raw_decode(pagina, achado.end())[0]
            except ValueError:
                continue

    def _montar(self, item, dono):
        item['user'] = {**(item.get('user') or {}), 'username': dono.get('username')}
        info = self._extract_product(item)
        return info if info.get('formats') else None

    def _falhar(self, motivo=None):
        raise ExtractorError('MOTIVO ' + ' | '.join([*self._motivos, *([motivo] if motivo else [])]), expected=True)

    @staticmethod
    def _mesmo_usuario(dados, usuario):
        return str((dados or {}).get('username') or '').lower() == usuario.lower()

    def _dono_pela_pagina(self, url, usuario):
        pagina = self._download_webpage(url, usuario, 'Procurando o dono do story', fatal=False) or ''
        for dados in self._trechos(pagina, r'"user":\s*(?={)'):
            if self._mesmo_usuario(dados, usuario) and (dados.get('pk') or dados.get('id')):
                return dados
        self._motivos.append('página: dono ausente')

    def _consultar(self, nome, caminho, video_id, procurado):
        csrf = self._get_cookies('https://www.instagram.com/').get('csrftoken')
        cabecalhos = {
            **self._api_headers,
            'X-Requested-With': 'XMLHttpRequest',
            'Referer': 'https://www.instagram.com/',
            **({'X-CSRFToken': csrf.value} if csrf else {}),
        }
        for endereco in _ENDERECOS:
            origem = f'{nome} {endereco.split("/")[2].split(".")[0]}'
            resposta = self._download_webpage_handle(
                endereco + caminho, video_id, f'Consultando {nome}',
                fatal=False, errnote=False, headers=cabecalhos, expected_status=lambda _: True)
            if not resposta:
                self._motivos.append(f'{origem}: sem resposta')
                continue
            texto, conexao = resposta
            dados = self._parse_json(texto, video_id, fatal=False, errnote=False)
            achado = traverse_obj(dados, procurado)
            if achado:
                return achado
            if not isinstance(dados, dict):
                login = '/accounts/login' in conexao.url
                motivo = f'{conexao.status} {"login_required" if login else "resposta inesperada"}'
            elif conexao.status == 200 and dados.get('status') == 'ok':
                motivo = '200 vazio'
            else:
                motivo = f'{conexao.status} {str(dados.get("message") or "sem mensagem")[:60]}'
            self._motivos.append(f'{origem}: {motivo}')
            if conexao.status == 429 or any(p in motivo.lower() for p in _PARAR):
                self._falhar()
        return None

    def _completar(self, item):
        if not isinstance(item, dict) or not self._eh_melhores(item):
            return item
        if traverse_obj(item, ('video_versions', 0, 'url', {url_or_none})) or traverse_obj(
                item, ('image_versions2', 'candidates', 0, 'url', {url_or_none})):
            return item
        pk = traverse_obj(item, ('pk', {str_or_none}), ('id', {str_or_none}))
        if not pk:
            return item
        return self._consultar('story', f'/media/{pk}/info/', pk, ('items', 0, {dict})) or item

    @staticmethod
    def _eh_melhores(item):
        return str((item or {}).get('audience') or '').lower() in ('besties', 'close_friends', 'best_friends')

    def _extract_product(self, product_info, *args, **kwargs):
        info = super()._extract_product(product_info, *args, **kwargs)
        if not info.get('formats') and isinstance(product_info, dict) and self._configuration_arg('fotos', ie_key='Instagram'):
            imagens = traverse_obj(product_info, (
                'image_versions2', 'candidates', lambda _, v: url_or_none(v['url'])))
            codigo = traverse_obj(product_info, ('pk', {_pk_to_id}))
            if imagens and codigo:
                info['id'] = codigo
                maior = max(imagens, key=lambda t: (t.get('width') or 0) * (t.get('height') or 0))
                ext = determine_ext(maior['url'], 'jpg')
                info['formats'] = [{
                    'format_id': 'foto',
                    'url': maior['url'],
                    'width': maior.get('width'),
                    'height': maior.get('height'),
                    'ext': ext if ext in _FOTOS else 'jpg',
                }]
                info['title'] = f'Foto de {info.get("channel") or "story"}'
        if isinstance(info, dict) and isinstance(product_info, dict):
            publico = 'melhores' if self._eh_melhores(product_info) else 'normal'
            info['meubaixador_publico'] = publico
            for entrada in info.get('entries') or []:
                if isinstance(entrada, dict):
                    entrada['meubaixador_publico'] = publico
        return info
