# Генератор сценария JMeter для ЛР2: python3 make_jmx.py IS2.jmx
from xml.sax.saxutils import escape
import sys

def attr(s): return escape(s, {'"': '&quot;'})

class E:
    def __init__(self, tag, gui, cls, name, props, children=None, enabled=True):
        self.tag, self.gui, self.cls, self.name, self.props = tag, gui, cls, name, props
        self.children = children or []
        self.enabled = enabled
    def add(self, *c): self.children.extend(c); return self

def sp(name, value): return f'<stringProp name="{attr(name)}">{escape(str(value))}</stringProp>'
def bp(name, value): return f'<boolProp name="{name}">{"true" if value else "false"}</boolProp>'
def ip(name, value): return f'<intProp name="{name}">{value}</intProp>'
def lp(name, value): return f'<longProp name="{name}">{value}</longProp>'

def render(e, ind=2):
    pad = '  ' * ind
    out = [f'{pad}<{e.tag} guiclass="{e.gui}" testclass="{e.cls}" testname="{attr(e.name)}" enabled="{"true" if e.enabled else "false"}">']
    for p in e.props: out.append(pad + '  ' + p)
    out.append(f'{pad}</{e.tag}>')
    if e.children:
        out.append(f'{pad}<hashTree>')
        for c in e.children: out.append(render(c, ind + 1))
        out.append(f'{pad}</hashTree>')
    else:
        out.append(f'{pad}<hashTree/>')
    return '\n'.join(out)

def args_prop(pairs, name='Arguments.arguments'):
    items = ''.join(
        f'<elementProp name="{attr(k)}" elementType="Argument">{sp("Argument.name", k)}{sp("Argument.value", v)}{sp("Argument.metadata", "=")}{sp("Argument.desc", d)}</elementProp>'
        for k, v, d in pairs)
    return f'<collectionProp name="{name}">{items}</collectionProp>'

def http(name, method, path, body=None, children=()):
    props = []
    if body is not None:
        props.append(bp('HTTPSampler.postBodyRaw', True))
        props.append('<elementProp name="HTTPsampler.Arguments" elementType="Arguments"><collectionProp name="Arguments.arguments">'
                     '<elementProp name="" elementType="HTTPArgument">' + bp('HTTPArgument.always_encode', False)
                     + sp('Argument.value', body) + sp('Argument.metadata', '=') + '</elementProp></collectionProp></elementProp>')
    else:
        props.append('<elementProp name="HTTPsampler.Arguments" elementType="Arguments" guiclass="HTTPArgumentsPanel" testclass="Arguments" testname="Параметры"><collectionProp name="Arguments.arguments"/></elementProp>')
    props += [sp('HTTPSampler.domain', ''), sp('HTTPSampler.port', ''), sp('HTTPSampler.protocol', ''),
              sp('HTTPSampler.contentEncoding', 'UTF-8'), sp('HTTPSampler.path', '/${CTX}/api' + path),
              sp('HTTPSampler.method', method), bp('HTTPSampler.follow_redirects', True),
              bp('HTTPSampler.auto_redirects', False), bp('HTTPSampler.use_keepalive', True),
              bp('HTTPSampler.DO_MULTIPART_POST', False), sp('HTTPSampler.embedded_url_re', ''),
              sp('HTTPSampler.connect_timeout', ''), sp('HTTPSampler.response_timeout', '')]
    return E('HTTPSamplerProxy', 'HttpTestSampleGui', 'HTTPSamplerProxy', name, props, list(children))

def codes(expected, name=None):
    """Проверка кода ответа (регулярное выражение); 4xx, если они ожидаемы, считаются успехом."""
    return E('ResponseAssertion', 'AssertionGui', 'ResponseAssertion', name or f'Код ответа {expected}', [
        f'<collectionProp name="Asserion.test_strings">{sp("0", "^(" + expected + ")$")}</collectionProp>',
        sp('Assertion.custom_message', 'Ожидался код ' + expected),
        sp('Assertion.test_field', 'Assertion.response_code'),
        bp('Assertion.assume_success', True), ip('Assertion.test_type', 1)])

def json_assert(path, expected, name):
    return E('JSONPathAssertion', 'JSONPathAssertionGui', 'JSONPathAssertion', name, [
        sp('JSON_PATH', path), sp('EXPECTED_VALUE', expected), bp('JSONVALIDATION', True),
        bp('EXPECT_NULL', False), bp('INVERT', False), bp('ISREGEX', False)])

def json_extract(names, paths, name='Извлечь из ответа'):
    return E('JSONPostProcessor', 'JSONPostProcessorGui', 'JSONPostProcessor', name, [
        sp('JSONPostProcessor.referenceNames', ';'.join(names)),
        sp('JSONPostProcessor.jsonPathExprs', ';'.join(paths)),
        sp('JSONPostProcessor.match_numbers', ';'.join(['1'] * len(names))),
        sp('JSONPostProcessor.defaultValues', ';'.join(['NOT_FOUND'] * len(names)))])

def groovy(tag, gui, name, script, params=''):
    return E(tag, gui, tag, name, [sp('scriptLanguage', 'groovy'), sp('parameters', params), sp('filename', ''),
                                   sp('cacheKey', 'true'), sp('script', script.strip() + '\n')])

def pre(name, script, params=''): return groovy('JSR223PreProcessor', 'TestBeanGUI', name, script, params)
def post(name, script, params=''): return groovy('JSR223PostProcessor', 'TestBeanGUI', name, script, params)
def gsampler(name, script, params=''): return groovy('JSR223Sampler', 'TestBeanGUI', name, script, params)
def gassert(name, script, params=''): return groovy('JSR223Assertion', 'TestBeanGUI', name, script, params)

def sync(name='Одновременный старт всех потоков группы'):
    # groupSize 0 = все потоки группы; таймаут, чтобы тест не зависал при сбое одного потока
    return E('SyncTimer', 'TestBeanGUI', 'SyncTimer', name, [ip('groupSize', 0), lp('timeoutInMs', 30000)])

def barrier(name):
    return E('TestAction', 'TestActionGui', 'TestAction', name, [
        ip('ActionProcessor.action', 1), ip('ActionProcessor.target', 0), sp('ActionProcessor.duration', '0')],
        [sync('Ждать все потоки')])

def if_first(name, children):
    return E('IfController', 'IfControllerPanel', 'IfController', name, [
        sp('IfController.condition', '${__groovy(ctx.getThreadNum() == 0,)}'),
        bp('IfController.evaluateAll', False), bp('IfController.useExpression', True)], children)

def if_thread(n, name, children):
    return E('IfController', 'IfControllerPanel', 'IfController', name, [
        sp('IfController.condition', '${__groovy(ctx.getThreadNum() == %d,)}' % n),
        bp('IfController.evaluateAll', False), bp('IfController.useExpression', True)], children)

def once(name, children):
    return E('OnceOnlyController', 'OnceOnlyControllerGui', 'OnceOnlyController', name, [], children)

def headers(name, pairs):
    items = ''.join(f'<elementProp name="" elementType="Header">{sp("Header.name", k)}{sp("Header.value", v)}</elementProp>' for k, v in pairs)
    return E('HeaderManager', 'HeaderPanel', 'HeaderManager', name, [f'<collectionProp name="HeaderManager.headers">{items}</collectionProp>'])

def round_counter():
    # номер итерации потока: 0, 1, 2, ... (свой у каждого потока, поэтому у всех потоков совпадает)
    return E('CounterConfig', 'CounterConfigGui', 'CounterConfig', 'Номер раунда (round)', [
        sp('CounterConfig.start', '0'), sp('CounterConfig.end', ''), sp('CounterConfig.incr', '1'),
        sp('CounterConfig.name', 'round'), sp('CounterConfig.format', ''),
        bp('CounterConfig.per_user', True), bp('CounterConfig.reset_on_tg_iteration', False)])

def thread_group(name, threads, loops, children, comment):
    children = [round_counter()] + list(children)
    return E('ThreadGroup', 'ThreadGroupGui', 'ThreadGroup', name, [
        sp('TestPlan.comments', comment),
        sp('ThreadGroup.on_sample_error', 'continue'),
        f'<elementProp name="ThreadGroup.main_controller" elementType="LoopController" guiclass="LoopControlPanel" testclass="LoopController" testname="Цикл">{bp("LoopController.continue_forever", False)}{sp("LoopController.loops", loops)}</elementProp>',
        sp('ThreadGroup.num_threads', threads), sp('ThreadGroup.ramp_time', '0'),
        bp('ThreadGroup.scheduler', False), sp('ThreadGroup.duration', ''), sp('ThreadGroup.delay', ''),
        bp('ThreadGroup.same_user_on_next_iteration', True)], children)

YAML = [headers('Content-Type: application/yaml', [('Content-Type', 'application/yaml')])]

def login(user, role):
    return once('Вход (один раз на поток)', [
        http(f'Вход {user} ({role})', 'POST', '/auth/login',
             '{"username": "%s", "role": "%s"}' % (user, role), [codes('200')])])

def vehicle_json(name, vtype, power, x, y, version=None):
    v = f', "version": {version}' if version else ''
    return ('{"name": "%s", "type": "%s", "enginePower": %s, "numberOfWheels": 4, "capacity": 5, '
            '"distanceTravelled": 100.5, "fuelConsumption": 10, "fuelType": "DIESEL", '
            '"coordinates": {"x": %s, "y": %s}%s}') % (name, vtype, power, x, y, v)

COUNT = '''
// счётчик кодов ответа по фазе и раунду; общий для всех потоков (props), потокобезопасный
def tg = ctx.getThreadGroup().getName()
def key = ['cnt', vars.get('RUN'), tg, Parameters, vars.get('round'), prev.getResponseCode()].join('|')
props.computeIfAbsent(key, { k -> new java.util.concurrent.atomic.AtomicInteger() }).incrementAndGet()
'''

CHECK = '''
// Проверка итогов фазы после того, как все потоки её прошли.
// Parameters: "<фаза> <коды>=<сколько> ...", где сколько — число, all (все потоки) или rest (все, кроме одного)
def tg = ctx.getThreadGroup().getName()
def round = vars.get('round')
int n = ctx.getThreadGroup().getNumThreads()
def args = Parameters.trim().split(/\\s+/)
def prefix = ['cnt', vars.get('RUN'), tg, args[0], round].join('|') + '|'
def actual = [:]
props.each { k, v -> if (k instanceof String && k.startsWith(prefix)) actual[k.substring(prefix.length())] = v.get() }
boolean ok = true
def lines = []
args.drop(1).each { spec ->
    def parts = spec.split('=')
    int got = parts[0].split(',').collect { c -> (actual[c] ?: 0) as int }.sum() as int
    int want = parts[1] == 'all' ? n : (parts[1] == 'rest' ? n - 1 : parts[1].toInteger())
    if (got != want) ok = false
    lines << "коды ${parts[0]}: ${got}, ожидалось ${want}"
}
int total = actual.values().sum(0) as int
if (total != n) { ok = false; lines << "всего ответов ${total}, ожидалось ${n}" }
SampleResult.setSuccessful(ok)
SampleResult.setResponseCode(ok ? '200' : '500')
SampleResult.setResponseMessage(ok ? 'OK' : 'Нарушено ожидаемое поведение')
return "Фаза ${args[0]}, раунд ${round}, потоков ${n}. Фактические коды: ${actual}\\n" + lines.join('\\n')
'''

SHARE = '''
// поток 1 публикует id и версию созданного объекта для второго потока
def r = vars.get('round')
props.put('obj|' + vars.get('RUN') + '|' + Parameters + '|' + r + '|id', vars.get('id'))
props.put('obj|' + vars.get('RUN') + '|' + Parameters + '|' + r + '|version', vars.get('version'))
'''

TAKE = '''
// взять id и версию объекта, созданного первым потоком в этом раунде
def r = vars.get('round')
vars.put('target', props.get('obj|' + vars.get('RUN') + '|' + Parameters + '|' + r + '|id'))
vars.put('targetVersion', props.get('obj|' + vars.get('RUN') + '|' + Parameters + '|' + r + '|version'))
'''

OWN_HISTORY = '''
// обычный пользователь должен видеть в истории только свои операции
def json = new groovy.json.JsonSlurper().parseText(prev.getResponseDataAsString())
def me = 'user' + (ctx.getThreadNum() + 1)
def foreign = json.items.findAll { it.username != me }
def badCount = json.items.findAll { it.status != 'SUCCESS' && it.addedCount != null }
if (json.items.isEmpty()) { AssertionResult.setFailure(true); AssertionResult.setFailureMessage('История пуста') }
if (foreign) { AssertionResult.setFailure(true); AssertionResult.setFailureMessage("Видны чужие операции: ${foreign*.id}") }
if (badCount) { AssertionResult.setFailure(true); AssertionResult.setFailureMessage("Число объектов у неуспешных операций: ${badCount*.id}") }
'''

ADMIN_HISTORY = '''
// администратор видит операции всех пользователей (их создала группа CRUD)
def json = new groovy.json.JsonSlurper().parseText(prev.getResponseDataAsString())
def users = json.items*.username as Set
if (!users.any { it.startsWith('user') }) {
    AssertionResult.setFailure(true)
    AssertionResult.setFailureMessage("Администратор не видит операции пользователей: ${users}")
}
'''

T = '${__threadNum}'
I_CRUD = '${round}'
X = '${__counter(FALSE,)}'

def yaml_vehicle(name, vtype, power, x, y, extra=''):
    return (f'  - name: {name}\n    type: {vtype}\n    enginePower: {power}\n    numberOfWheels: 4\n    capacity: 5\n'
            f'    fuelConsumption: 10\n    fuelType: DIESEL\n{extra}    coordinates: {{x: {x}, y: {y}}}\n')

key = f'{T}-{I_CRUD}'
crud = thread_group('CRUD', '${__P(users,5)}', '${__P(loops,5)}', [
    login(f'user{T}', 'USER'),
    http('Создать объект', 'POST', '/vehicles', vehicle_json(f'crud-${{RUN}}-{key}', 'CAR', 100, X, '${RUN_Y}'), [
        codes('200'), json_extract(['id', 'version'], ['$.id', '$.version'])]),
    http('Получить объект по id', 'GET', '/vehicles/${id}', None, [
        codes('200'), json_assert('$.name', f'crud-${{RUN}}-{key}', 'Имя совпадает')]),
    http('Изменить объект', 'PUT', '/vehicles/${id}',
         vehicle_json(f'crud-${{RUN}}-{key}', 'CAR', 150, X, '${RUN_Y}', '${version}'), [
        codes('200'), json_assert('$.enginePower', '150', 'Мощность изменилась'),
        json_extract(['newVersion'], ['$.version'], 'Новая версия')]),
    http('Изменить со старой версией → 409', 'PUT', '/vehicles/${id}',
         vehicle_json(f'crud-${{RUN}}-{key}', 'CAR', 999, X, '${RUN_Y}', '${version}'), [codes('409')]),
    http('Импорт корректного файла (3 объекта)', 'POST', f'/imports?fileName=ok-{key}.yaml',
         'vehicles:\n'
         + yaml_vehicle(f'imp-${{RUN}}-{key}', 'CAR', 120, X, '${RUN_Y}')
         + yaml_vehicle(f'imp-${{RUN}}-{key}', 'BICYCLE', 1, 1, 1, '    distanceTravelled: 12.5\n')
         + yaml_vehicle(f'Imp-${{RUN}}-{key}-sub', 'SUBMARINE', 900, X, '${RUN_Y}'),
         YAML + [codes('200'), json_assert('$.status', 'SUCCESS', 'Статус SUCCESS'),
                 json_assert('$.addedCount', '3', 'Добавлено 3 объекта')]),
    http('Импорт файла с ошибкой в 3-й записи → 400', 'POST', f'/imports?fileName=bad-{key}.yaml',
         'vehicles:\n'
         + yaml_vehicle(f'bad-${{RUN}}-{key}-1', 'BICYCLE', 1, 1, 1)
         + yaml_vehicle(f'bad-${{RUN}}-{key}-2', 'BICYCLE', 1, 1, 1)
         + yaml_vehicle(f'bad-${{RUN}}-{key}-3', 'BICYCLE', -5, 1, 1),
         YAML + [codes('400')]),
    http('Проверка: из файла с ошибкой не создано ни одного объекта', 'GET',
         f'/vehicles?filterField=name&filterValue=bad-${{RUN}}-{key}-', None,
         [codes('200'), json_assert('$.total', '0', 'Объектов 0')]),
    http('Импорт файла с повтором рег. имени внутри файла → 409', 'POST', f'/imports?fileName=dup-{key}.yaml',
         'vehicles:\n'
         + yaml_vehicle(f'dup-${{RUN}}-{key}-x', 'CAR', 200, X, '${RUN_Y}')
         + yaml_vehicle(f'DUP-${{RUN}}-{key}-x', 'SUBMARINE', 300, X, '${RUN_Y}'),
         YAML + [codes('409')]),
    http('Проверка: из конфликтного файла не создано ни одного объекта', 'GET',
         f'/vehicles?filterField=name&filterValue=dup-${{RUN}}-{key}-x', None,
         [codes('200'), json_assert('$.total', '0', 'Объектов 0')]),
    http('История импорта: только свои операции', 'GET', '/imports?size=100', None,
         [codes('200'), gassert('Чужих операций нет', OWN_HISTORY)]),
    http('Удалить объект (с актуальной версией)', 'DELETE', '/vehicles/${id}?version=${newVersion}', None, [codes('204')]),
    http('Удалённый объект не найден → 404', 'GET', '/vehicles/${id}', None, [codes('404')]),
], 'Несколько обычных пользователей одновременно создают, читают, изменяют, удаляют и импортируют объекты.')

I_ADM = '${round}'
admins = thread_group('ADMINS', '2', '${__P(rounds,5)}', [
    login(f'admin{T}', 'ADMIN'),
    if_first('Поток 1 создаёт два общих объекта', [
        http('Создать объект A', 'POST', '/vehicles', vehicle_json(f'race-${{RUN}}-{I_ADM}-A', 'HOVERBOARD', 10, X, '${RUN_Y}'),
             [codes('200'), json_extract(['id', 'version'], ['$.id', '$.version']), post('Опубликовать A', SHARE, 'A')]),
        http('Создать объект B', 'POST', '/vehicles', vehicle_json(f'race-${{RUN}}-{I_ADM}-B', 'HOVERBOARD', 10, X, '${RUN_Y}'),
             [codes('200'), json_extract(['id', 'version'], ['$.id', '$.version']), post('Опубликовать B', SHARE, 'B')]),
    ]),
    barrier('Барьер: объекты созданы'),
    http('Оба администратора одновременно изменяют A', 'PUT', '/vehicles/${target}',
         vehicle_json(f'race-${{RUN}}-{I_ADM}-A', 'HOVERBOARD', f'{T}00', X, '${RUN_Y}', '${targetVersion}'),
         [pre('Взять A', TAKE, 'A'), sync(), codes('200|409'), post('Учесть код', COUNT, 'update')]),
    barrier('Барьер: изменения завершены'),
    if_first('Проверка изменения', [gsampler('Ровно одно изменение прошло, второе получило 409', CHECK, 'update 200=1 409=1')]),
    http('Оба администратора одновременно удаляют A', 'DELETE', '/vehicles/${target}', None,
         [pre('Взять A', TAKE, 'A'), sync(), codes('204|404'), post('Учесть код', COUNT, 'delete')]),
    barrier('Барьер: удаления завершены'),
    if_first('Проверка удаления', [gsampler('Ровно одно удаление прошло, второе получило 404', CHECK, 'delete 204=1 404=1')]),
    barrier('Барьер перед изменением и удалением B'),
    if_thread(0, 'Администратор 1 изменяет B', [
        http('Изменить B', 'PUT', '/vehicles/${target}',
             vehicle_json(f'race-${{RUN}}-{I_ADM}-B', 'HOVERBOARD', 77, X, '${RUN_Y}', '${targetVersion}'),
             [pre('Взять B', TAKE, 'B'), codes('200|404|409'), post('Учесть код', COUNT, 'mixed')])]),
    if_thread(1, 'Администратор 2 удаляет B', [
        http('Удалить B (с версией)', 'DELETE', '/vehicles/${target}?version=${targetVersion}', None,
             [pre('Взять B', TAKE, 'B'), codes('204|404|409'), post('Учесть код', COUNT, 'mixed')])]),
    barrier('Барьер: изменение и удаление B завершены'),
    if_first('Проверка изменения/удаления', [
        gsampler('Прошла ровно одна операция из двух', CHECK, 'mixed 200,204=1 404,409=1')]),
    if_first('История импорта администратора', [
        http('История импорта: администратор видит всех', 'GET', '/imports?size=100', None,
             [codes('200'), gassert('Видны операции пользователей', ADMIN_HISTORY)])]),
], 'Два администратора в одно и то же время изменяют и удаляют один и тот же объект.')

I_U = '${round}'
PARK_X = '${__groovy(5000 + vars.get("round").toInteger(),)}'
unique = thread_group('UNIQUE', '${__P(racers,10)}', '${__P(rounds,5)}', [
    login(f'racer{T}', 'USER'),
    http('Все создают CAR мощностью 30 с одним именем', 'POST', '/vehicles',
         vehicle_json(f'small-${{RUN}}-{I_U}-x', 'CAR', 30, X, '${RUN_Y}'),
         [sync(), codes('200'), post('Учесть код', COUNT, 'small')]),
    barrier('Барьер'),
    if_first('Проверка', [gsampler('Незарегистрированные машины: созданы все', CHECK, 'small 200=all')]),
    http('Все создают CAR мощностью 100 с одним именем', 'POST', '/vehicles',
         vehicle_json(f'uniq-${{RUN}}-{I_U}-x', 'CAR', 100, X, '${RUN_Y}'),
         [sync(), codes('200|409'), post('Учесть код', COUNT, 'name')]),
    barrier('Барьер'),
    if_first('Проверка', [
        gsampler('Госрегистрация: создан ровно один', CHECK, 'name 200=1 409=rest'),
        http('В БД ровно один объект с этим именем', 'GET', f'/vehicles?filterField=name&filterValue=uniq-${{RUN}}-{I_U}-x',
             None, [codes('200'), json_assert('$.total', '1', 'Объект один')])]),
    http('Все ставят CAR в одну точку', 'POST', '/vehicles',
         vehicle_json(f'park-${{RUN}}-{I_U}-{T}', 'CAR', 10, PARK_X, '${RUN_Y}'),
         [sync(), codes('200|409'), post('Учесть код', COUNT, 'parking')]),
    barrier('Барьер'),
    if_first('Проверка', [gsampler('Парковочное место: занял ровно один', CHECK, 'parking 200=1 409=rest')]),
    http('Все импортируют файл с одним и тем же рег. именем', 'POST', f'/imports?fileName=race-{I_U}-{T}.yaml',
         'vehicles:\n'
         + yaml_vehicle(f'bike-${{RUN}}-{I_U}-{T}', 'BICYCLE', 1, 1, 1)
         + yaml_vehicle(f'imprace-${{RUN}}-{I_U}-x', 'SUBMARINE', 700, X, '${RUN_Y}'),
         YAML + [sync(), codes('200|409'), post('Учесть код', COUNT, 'import')]),
    barrier('Барьер'),
    if_first('Проверка', [
        gsampler('Импорт: успешен ровно один файл', CHECK, 'import 200=1 409=rest'),
        http('Из проигравших файлов не создан ни один велосипед', 'GET',
             f'/vehicles?filterField=name&filterValue=bike-${{RUN}}-{I_U}-', None,
             [codes('200'), json_assert('$.total', '1', 'Велосипед один (из успешного файла)')])]),
], 'Несколько пользователей одновременно создают объекты с одним и тем же уникальным значением.')

plan = E('TestPlan', 'TestPlanGui', 'TestPlan', 'ЛР2: одновременная работа пользователей с IS2', [
    sp('TestPlan.comments', 'Запуск: jmeter -n -t IS2.jmx -Jhost=localhost -Jport=8080 -Jusers=5 -Jloops=5 -Jracers=10 -Jrounds=5 -l results.jtl -e -o report'),
    bp('TestPlan.functional_mode', False), bp('TestPlan.tearDown_on_shutdown', True),
    bp('TestPlan.serialize_threadgroups', True),
    '<elementProp name="TestPlan.user_defined_variables" elementType="Arguments" guiclass="ArgumentsPanel" testclass="Arguments" testname="Переменные">'
    + args_prop([
        ('HOST', '${__P(host,localhost)}', 'сервер WildFly'),
        ('PORT', '${__P(port,8080)}', 'порт'),
        ('CTX', '${__P(ctx,IS2)}', 'контекст приложения'),
        ('RUN', '${__time(,)}', 'метка запуска: делает имена уникальными между запусками'),
        ('RUN_Y', '${__groovy((System.currentTimeMillis().intdiv(1000) % 990) - 330,)}', 'y для точек этого запуска'),
    ]) + '</elementProp>',
    sp('TestPlan.user_define_classpath', '')], [
    E('ConfigTestElement', 'HttpDefaultsGui', 'ConfigTestElement', 'Сервер по умолчанию', [
        '<elementProp name="HTTPsampler.Arguments" elementType="Arguments" guiclass="HTTPArgumentsPanel" testclass="Arguments" testname="Параметры"><collectionProp name="Arguments.arguments"/></elementProp>',
        sp('HTTPSampler.domain', '${HOST}'), sp('HTTPSampler.port', '${PORT}'), sp('HTTPSampler.protocol', 'http'),
        sp('HTTPSampler.contentEncoding', 'UTF-8')]),
    headers('JSON по умолчанию', [('Content-Type', 'application/json'), ('Accept', 'application/json')]),
    E('CookieManager', 'CookiePanel', 'CookieManager', 'Cookie (своя сессия у каждого потока)', [
        '<collectionProp name="CookieManager.cookies"/>', bp('CookieManager.clearEachIteration', False),
        bp('CookieManager.controlledByThreadGroup', False)]),
    crud, admins, unique,
    E('ResultCollector', 'SummaryReport', 'ResultCollector', 'Сводный отчёт', [bp('ResultCollector.error_logging', False),
        '<objProp><name>saveConfig</name><value class="SampleSaveConfiguration"><time>true</time><latency>true</latency><timestamp>true</timestamp><success>true</success><label>true</label><code>true</code><message>true</message><threadName>true</threadName><dataType>true</dataType><encoding>false</encoding><assertions>true</assertions><subresults>true</subresults><responseData>false</responseData><samplerData>false</samplerData><xml>false</xml><fieldNames>true</fieldNames><responseHeaders>false</responseHeaders><requestHeaders>false</requestHeaders><responseDataOnError>false</responseDataOnError><saveAssertionResultsFailureMessage>true</saveAssertionResultsFailureMessage><assertionsResultsToSave>0</assertionsResultsToSave><bytes>true</bytes><sentBytes>true</sentBytes><url>true</url><threadCounts>true</threadCounts><idleTime>true</idleTime><connectTime>true</connectTime></value></objProp>',
        sp('filename', '')]),
    E('ResultCollector', 'ViewResultsFullVisualizer', 'ResultCollector', 'Дерево результатов', [bp('ResultCollector.error_logging', False),
        '<objProp><name>saveConfig</name><value class="SampleSaveConfiguration"><time>true</time><latency>true</latency><timestamp>true</timestamp><success>true</success><label>true</label><code>true</code><message>true</message><threadName>true</threadName><dataType>true</dataType><encoding>false</encoding><assertions>true</assertions><subresults>true</subresults><responseData>false</responseData><samplerData>false</samplerData><xml>false</xml><fieldNames>true</fieldNames><responseHeaders>false</responseHeaders><requestHeaders>false</requestHeaders><responseDataOnError>false</responseDataOnError><saveAssertionResultsFailureMessage>true</saveAssertionResultsFailureMessage><assertionsResultsToSave>0</assertionsResultsToSave><bytes>true</bytes><sentBytes>true</sentBytes><url>true</url><threadCounts>true</threadCounts><idleTime>true</idleTime><connectTime>true</connectTime></value></objProp>',
        sp('filename', '')]),
])

xml = ('<?xml version="1.0" encoding="UTF-8"?>\n<jmeterTestPlan version="1.2" properties="5.0" jmeter="5.6.3">\n  <hashTree>\n'
       + render(plan, 2) + '\n  </hashTree>\n</jmeterTestPlan>\n')
open(sys.argv[1], 'w', encoding='utf-8').write(xml)
