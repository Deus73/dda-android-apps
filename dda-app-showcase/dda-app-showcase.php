<?php
/**
 * Plugin Name: DDA App Showcase
 * Description: Presenteer en verkoop Android-, iOS- en webapps op een professionele manier. Shortcode: [dda_apps]
 * Version: 1.1.5
 * Author: Digital Dope Advisors
 * Text Domain: dda-app-showcase
 */

if (!defined('ABSPATH')) exit;

class DDA_App_Showcase {
    const CPT = 'dda_app';
    const META = [
        'subtitle' => '_dda_subtitle',
        'platforms' => '_dda_platforms', // array
        'price' => '_dda_price',
        'price_note' => '_dda_price_note',
        'buy_url' => '_dda_buy_url',
        'buy_label' => '_dda_buy_label',
        'demo_url' => '_dda_demo_url',
        'demo_label' => '_dda_demo_label',
        'badge' => '_dda_badge',
        'features' => '_dda_features', // newline list
        'gallery' => '_dda_gallery', // attachment IDs comma
        'android_url' => '_dda_android_url',
        'ios_url' => '_dda_ios_url',
        'web_url' => '_dda_web_url',
        'featured' => '_dda_featured',
        'accent' => '_dda_accent',
    ];

    public function __construct() {
        add_action('init', [$this, 'register_cpt']);
        add_action('add_meta_boxes', [$this, 'meta_boxes']);
        add_action('save_post_' . self::CPT, [$this, 'save_meta']);
        add_action('admin_enqueue_scripts', [$this, 'admin_assets']);
        add_action('wp_enqueue_scripts', [$this, 'frontend_assets']);
        add_shortcode('dda_apps', [$this, 'shortcode']);
        add_shortcode('dda_app', [$this, 'shortcode_single']);
        add_filter('manage_' . self::CPT . '_posts_columns', [$this, 'columns']);
        add_action('manage_' . self::CPT . '_posts_custom_column', [$this, 'column_content'], 10, 2);
        add_action('admin_menu', [$this, 'settings_menu']);
        add_action('admin_init', [$this, 'register_settings']);
        add_filter('the_content', [$this, 'auto_insert']);
        add_action('template_redirect', [$this, 'maybe_render_page']);
    }

    public function register_cpt() {
        register_post_type(self::CPT, [
            'labels' => [
                'name' => 'Apps',
                'singular_name' => 'App',
                'add_new_item' => 'Nieuwe app toevoegen',
                'edit_item' => 'App bewerken',
                'new_item' => 'Nieuwe app',
                'view_item' => 'Bekijk app',
                'search_items' => 'Zoek apps',
                'not_found' => 'Geen apps gevonden',
                'menu_name' => 'DDA Apps',
            ],
            'public' => true,
            'show_in_rest' => true,
            'menu_icon' => 'dashicons-smartphone',
            'supports' => ['title', 'editor', 'thumbnail', 'excerpt', 'page-attributes'],
            'has_archive' => false,
            'rewrite' => ['slug' => 'apps'],
        ]);
    }

    public function meta_boxes() {
        add_meta_box('dda_app_details', 'App details & verkoop', [$this, 'render_meta'], self::CPT, 'normal', 'high');
    }

    private function get($post_id, $key, $default = '') {
        $v = get_post_meta($post_id, self::META[$key], true);
        if ($v === '' || $v === null) return $default;
        return $v;
    }

    public function render_meta($post) {
        wp_nonce_field('dda_app_save', 'dda_app_nonce');
        $p = $post->ID;
        $platforms = (array) get_post_meta($p, self::META['platforms'], true);
        $fields = [
            'subtitle' => $this->get($p,'subtitle'),
            'badge' => $this->get($p,'badge'),
            'price' => $this->get($p,'price'),
            'price_note' => $this->get($p,'price_note'),
            'buy_url' => $this->get($p,'buy_url'),
            'buy_label' => $this->get($p,'buy_label', 'Kopen'),
            'demo_url' => $this->get($p,'demo_url'),
            'demo_label' => $this->get($p,'demo_label', 'Bekijk demo'),
            'android_url' => $this->get($p,'android_url'),
            'ios_url' => $this->get($p,'ios_url'),
            'web_url' => $this->get($p,'web_url'),
            'features' => $this->get($p,'features'),
            'gallery' => $this->get($p,'gallery'),
            'accent' => $this->get($p,'accent', '#6ee7b7'),
            'featured' => $this->get($p,'featured'),
        ];
        ?>
        <style>
            .dda-grid{display:grid;grid-template-columns:1fr 1fr;gap:14px}
            .dda-field{margin-bottom:12px}.dda-field label{display:block;font-weight:600;margin-bottom:4px}
            .dda-field input[type=text],.dda-field input[type=url],.dda-field textarea{width:100%}
            .dda-full{grid-column:1/-1}.dda-help{color:#666;font-size:12px;margin-top:4px}
            .dda-checks label{margin-right:14px;font-weight:400}
            .dda-gallery-preview{display:flex;gap:8px;flex-wrap:wrap;margin-top:8px}
            .dda-gallery-preview img{width:72px;height:72px;object-fit:cover;border-radius:6px;border:1px solid #ddd}
        </style>
        <div class="dda-grid">
            <div class="dda-field"><label>Subtitel / korte belofte</label><input type="text" name="dda_subtitle" value="<?php echo esc_attr($fields['subtitle']); ?>" placeholder="Bijv. Slimme OV-reisplanner voor Nederland"></div>
            <div class="dda-field"><label>Badge</label><input type="text" name="dda_badge" value="<?php echo esc_attr($fields['badge']); ?>" placeholder="Bijv. Nieuw, Populair, Pro"></div>
            <div class="dda-field"><label>Prijs</label><input type="text" name="dda_price" value="<?php echo esc_attr($fields['price']); ?>" placeholder="Bijv. €29 / €4,99 p/m / Gratis"></div>
            <div class="dda-field"><label>Prijs-toelichting</label><input type="text" name="dda_price_note" value="<?php echo esc_attr($fields['price_note']); ?>" placeholder="Bijv. eenmalig, incl. updates"></div>
            <div class="dda-field"><label>Koop/aanvraag URL</label><input type="url" name="dda_buy_url" value="<?php echo esc_attr($fields['buy_url']); ?>" placeholder="https://... (betaallink, WooCommerce, Stripe, mailto)"></div>
            <div class="dda-field"><label>Koopknop tekst</label><input type="text" name="dda_buy_label" value="<?php echo esc_attr($fields['buy_label']); ?>" placeholder="Kopen"></div>
            <div class="dda-field"><label>Demo/website URL</label><input type="url" name="dda_demo_url" value="<?php echo esc_attr($fields['demo_url']); ?>" placeholder="https://..."></div>
            <div class="dda-field"><label>Demo knop tekst</label><input type="text" name="dda_demo_label" value="<?php echo esc_attr($fields['demo_label']); ?>" placeholder="Bekijk demo"></div>
            <div class="dda-field"><label>Android URL</label><input type="url" name="dda_android_url" value="<?php echo esc_attr($fields['android_url']); ?>" placeholder="Play Store / APK / download link"></div>
            <div class="dda-field"><label>iOS URL</label><input type="url" name="dda_ios_url" value="<?php echo esc_attr($fields['ios_url']); ?>" placeholder="App Store link"></div>
            <div class="dda-field"><label>Webapp URL</label><input type="url" name="dda_web_url" value="<?php echo esc_attr($fields['web_url']); ?>" placeholder="https://..."></div>
            <div class="dda-field"><label>Accentkleur</label><input type="text" name="dda_accent" value="<?php echo esc_attr($fields['accent']); ?>" placeholder="#6ee7b7"><div class="dda-help">Wordt gebruikt voor knoppen/accents in de kaart.</div></div>
            <div class="dda-field dda-full dda-checks"><label>Platformen</label>
                <?php foreach (['android'=>'Android','ios'=>'iOS','web'=>'Webapp'] as $k=>$label): ?>
                    <label><input type="checkbox" name="dda_platforms[]" value="<?php echo esc_attr($k); ?>" <?php checked(in_array($k, $platforms)); ?>> <?php echo esc_html($label); ?></label>
                <?php endforeach; ?>
            </div>
            <div class="dda-field dda-full"><label><input type="checkbox" name="dda_featured" value="1" <?php checked($fields['featured'], '1'); ?>> Uitgelicht (grotere kaart)</label></div>
            <div class="dda-field dda-full"><label>Features (één per regel)</label><textarea name="dda_features" rows="6" placeholder="Realtime vertrektijden&#10;Offline support&#10;Donkere modus"><?php echo esc_textarea($fields['features']); ?></textarea></div>
            <div class="dda-field dda-full"><label>Screenshot/galerij IDs</label>
                <input type="text" id="dda_gallery" name="dda_gallery" value="<?php echo esc_attr($fields['gallery']); ?>" placeholder="Bijv. 123,124,125">
                <div class="dda-help">Gebruik de mediabibliotheek en plak attachment IDs (komma-gescheiden), of klik op “Selecteer afbeeldingen”.</div>
                <p><button type="button" class="button" id="dda_gallery_pick">Selecteer afbeeldingen</button></p>
                <div class="dda-gallery-preview" id="dda_gallery_preview">
                    <?php foreach (array_filter(array_map('intval', explode(',', $fields['gallery']))) as $id): $img = wp_get_attachment_image_url($id,'thumbnail'); if($img): ?><img src="<?php echo esc_url($img); ?>" alt=""><?php endif; endforeach; ?>
                </div>
            </div>
        </div>
        <?php
    }

    public function save_meta($post_id) {
        if (!isset($_POST['dda_app_nonce']) || !wp_verify_nonce($_POST['dda_app_nonce'], 'dda_app_save')) return;
        if (defined('DOING_AUTOSAVE') && DOING_AUTOSAVE) return;
        if (!current_user_can('edit_post', $post_id)) return;
        $text = ['subtitle','badge','price','price_note','buy_label','demo_label','features','gallery','accent'];
        foreach ($text as $k) {
            if (isset($_POST['dda_'.$k])) update_post_meta($post_id, self::META[$k], sanitize_textarea_field(wp_unslash($_POST['dda_'.$k])));
        }
        $urls = ['buy_url','demo_url','android_url','ios_url','web_url'];
        foreach ($urls as $k) {
            if (isset($_POST['dda_'.$k])) update_post_meta($post_id, self::META[$k], esc_url_raw(wp_unslash($_POST['dda_'.$k])));
        }
        $platforms = isset($_POST['dda_platforms']) ? array_values(array_intersect((array)$_POST['dda_platforms'], ['android','ios','web'])) : [];
        update_post_meta($post_id, self::META['platforms'], $platforms);
        update_post_meta($post_id, self::META['featured'], isset($_POST['dda_featured']) ? '1' : '');
    }

    public function admin_assets($hook) {
        $screen = get_current_screen();
        if (!$screen || $screen->post_type !== self::CPT) return;
        wp_enqueue_media();
        wp_add_inline_script('jquery', "jQuery(function($){ $('#dda_gallery_pick').on('click', function(e){ e.preventDefault(); const frame = wp.media({title:'Selecteer screenshots', multiple:true, library:{type:'image'}}); frame.on('select', function(){ const ids = frame.state().get('selection').map(a=>a.id).toArray(); $('#dda_gallery').val(ids.join(',')); const prev=$('#dda_gallery_preview').empty(); frame.state().get('selection').each(function(a){ const url=(a.attributes.sizes&&a.attributes.sizes.thumbnail?a.attributes.sizes.thumbnail.url:a.attributes.url); prev.append($('<img>').attr('src',url)); }); }); frame.open(); }); });");
    }

    public function frontend_assets() {
        $css = plugins_url('assets/showcase.css', __FILE__);
        $js = plugins_url('assets/showcase.js', __FILE__);
        wp_register_style('dda-app-showcase', $css, [], '1.0.0');
        wp_register_script('dda-app-showcase', $js, [], '1.0.0', true);
    }


    public function settings_menu() {
        add_submenu_page('edit.php?post_type=' . self::CPT, 'DDA Apps instellingen', 'Instellingen', 'manage_options', 'dda-app-showcase', [$this, 'settings_page']);
    }
    public function register_settings() {
        register_setting('dda_app_showcase', 'dda_apps_auto_page_id', ['type'=>'integer','sanitize_callback'=>'absint','default'=>0]);
        register_setting('dda_app_showcase', 'dda_apps_auto_position', ['type'=>'string','sanitize_callback'=>'sanitize_text_field','default'=>'before']);
    }
    public function settings_page() {
        if (!current_user_can('manage_options')) return;
        $page_id = (int) get_option('dda_apps_auto_page_id', 0);
        $pos = get_option('dda_apps_auto_position', 'before');
        $pages = get_pages(['sort_column'=>'post_title','sort_order'=>'asc']);
        ?>
        <div class="wrap"><h1>DDA App Showcase</h1>
        <p>Plaats de shortcode <code>[dda_apps]</code> op een pagina, of kies hieronder een pagina waar het app-menu automatisch bovenaan wordt ingevoegd.</p>
        <form method="post" action="options.php">
            <?php settings_fields('dda_app_showcase'); ?>
            <table class="form-table">
                <tr><th scope="row"><label for="dda_apps_auto_page_id">Automatisch tonen op pagina</label></th>
                <td><select name="dda_apps_auto_page_id" id="dda_apps_auto_page_id"><option value="0">— Niet automatisch —</option>
                <?php foreach ($pages as $pg): ?><option value="<?php echo esc_attr($pg->ID); ?>" <?php selected($page_id, $pg->ID); ?>><?php echo esc_html($pg->post_title); ?></option><?php endforeach; ?>
                </select><p class="description">Nieuwe apps verschijnen automatisch als tab in het menu.</p></td></tr>
                <tr><th scope="row">Positie</th><td>
                    <label><input type="radio" name="dda_apps_auto_position" value="before" <?php checked($pos,'before'); ?>> Bovenaan pagina-inhoud</label><br>
                    <label><input type="radio" name="dda_apps_auto_position" value="after" <?php checked($pos,'after'); ?>> Onderaan pagina-inhoud</label>
                </td></tr>
            </table>
            <?php submit_button(); ?>
        </form>
        <hr>
        <p><strong>Shortcode:</strong> <code>[dda_apps]</code> &nbsp;|&nbsp; <code>[dda_apps menu="0"]</code> &nbsp;|&nbsp; <code>[dda_app id="123"]</code></p>
        </div>
        <?php
    }

    public function maybe_render_page() {
        if (is_admin()) return;
        $page_id = (int) get_option('dda_apps_auto_page_id', 0);
        if (!$page_id) return;
        $qo = get_queried_object();
        $slug_match = ($qo && isset($qo->post_name) && $qo->post_name === get_post_field('post_name', $page_id));
        if (!is_page($page_id) && get_queried_object_id() !== $page_id && !$slug_match) return;
        // Serve clean full page for this selected app page.
        status_header(200);
        nocache_headers();
        wp_enqueue_style('dda-app-showcase');
        wp_enqueue_script('dda-app-showcase');
        $content = do_shortcode('[dda_apps]');
        ?><!doctype html><html <?php language_attributes(); ?>><head><meta charset="<?php bloginfo('charset'); ?>"><meta name="viewport" content="width=device-width, initial-scale=1"><?php wp_head(); ?>
        <style>body{margin:0;background:#091017}.dda-page-wrap{max-width:1180px;margin:0 auto;padding:24px 18px 60px}.dda-toplink{display:inline-block;margin-bottom:18px;color:#9fb0c3;text-decoration:none;font:600 14px/1.2 system-ui}</style>
        </head><body <?php body_class('dda-apps-page'); ?>>
        <div class="dda-page-wrap"><a class="dda-toplink" href="<?php echo esc_url(home_url('/')); ?>">← <?php echo esc_html(get_bloginfo('name')); ?></a><?php echo $content; ?></div>
        <?php wp_footer(); ?></body></html><?php
        exit;
    }

    public function auto_insert($content) {
        if (is_admin() || !is_singular('page')) return $content;
        $page_id = (int) get_option('dda_apps_auto_page_id', 0);
        if (!$page_id || get_queried_object_id() !== $page_id) return $content;
        if (strpos($content, '[dda_apps') !== false || strpos($content, 'dda-showcase') !== false) return $content;
        static $done = false;
        if ($done) return $content;
        $done = true;
        $html = do_shortcode('[dda_apps]');
        $pos = get_option('dda_apps_auto_position', 'before');
        return $pos === 'after' ? ($content . $html) : ($html . $content);
    }
    public function columns($cols) {
        $n = [];
        foreach ($cols as $k=>$v) { $n[$k]=$v; if ($k==='title') { $n['dda_platforms']='Platformen'; $n['dda_price']='Prijs'; $n['dda_featured']='Uitgelicht'; } }
        return $n;
    }
    public function column_content($col, $post_id) {
        if ($col==='dda_platforms') { $p=(array)get_post_meta($post_id,self::META['platforms'],true); echo esc_html($p?implode(', ', array_map('ucfirst',$p)):'—'); }
        if ($col==='dda_price') echo esc_html(get_post_meta($post_id,self::META['price'],true) ?: '—');
        if ($col==='dda_featured') echo get_post_meta($post_id,self::META['featured'],true)==='1' ? '★' : '—';
    }

    private function platform_icon($p) {
        $icons = [
            'android' => '<svg viewBox="0 0 24 24" aria-hidden="true"><path fill="currentColor" d="M17.6 9.48l1.84-3.18a.38.38 0 1 0-.66-.38l-1.86 3.22A7.94 7.94 0 0 0 12 8.1c-1.78 0-3.44.59-4.92 1.04L5.22 5.92a.38.38 0 1 0-.66.38L6.4 9.48A7.9 7.9 0 0 0 4 14.93V20a1 1 0 0 0 1 1h1.5v-5.5a.5.5 0 0 1 1 0V21h9v-5.5a.5.5 0 0 1 1 0V21H19a1 1 0 0 0 1-1v-5.07a7.9 7.9 0 0 0-2.4-5.45zM8.75 13.5a.75.75 0 1 1 0-1.5.75.75 0 0 1 0 1.5zm6.5 0a.75.75 0 1 1 0-1.5.75.75 0 0 1 0 1.5zM7.5 8.1 6.2 5.84A8.02 8.02 0 0 1 12 4c2.2 0 4.2.9 5.8 1.84L16.5 8.1h-9z"/></svg>',
            'ios' => '<svg viewBox="0 0 24 24" aria-hidden="true"><path fill="currentColor" d="M16.37 12.2c.01 2.36 2.07 3.15 2.09 3.16-.02.06-.33 1.12-1.08 2.22-.65.95-1.33 1.9-2.4 1.92-1.05.02-1.39-.62-2.59-.62-1.2 0-1.58.6-2.57.64-1.03.04-1.82-1.03-2.48-1.97C6 15.6 4.96 12.43 6.35 10.3c.69-1.2 1.93-1.96 3.27-1.98 1.02-.02 1.98.69 2.6.69.62 0 1.79-.85 3.02-.72.51.02 1.95.21 2.88 1.56-.07.05-1.72 1.01-1.75 3.35zM14.4 6.96c.55-.66.92-1.58.82-2.5-.79.03-1.75.53-2.32 1.19-.51.59-.96 1.53-.84 2.43.89.07 1.79-.45 2.34-1.12z"/></svg>',
            'web' => '<svg viewBox="0 0 24 24" aria-hidden="true"><path fill="currentColor" d="M12 2a10 10 0 1 0 0 20 10 10 0 0 0 0-20zm6.93 6h-2.95a15.65 15.65 0 0 0-1.38-3.56A8.03 8.03 0 0 1 18.93 8zM12 4.04c.83 1.2 1.48 2.53 1.91 3.96h-3.82c.43-1.43 1.08-2.76 1.91-3.96zM4.26 14a8.17 8.17 0 0 1 0-4h3.38a16.8 16.8 0 0 0-.14 2c0 .69.05 1.36.14 2H4.26zm.81 2h2.95c.32 1.27.78 2.47 1.38 3.56A8.03 8.03 0 0 1 5.07 16zm2.95-8H5.07a8.03 8.03 0 0 1 4.33-3.56A15.65 15.65 0 0 0 8.02 8zM12 19.96A13.6 13.6 0 0 1 10.09 16h3.82A13.6 13.6 0 0 1 12 19.96zM14.34 14H9.66a14.7 14.7 0 0 1-.16-2c0-.7.06-1.37.16-2h4.68c.1.63.16 1.3.16 2 0 .68-.06 1.35-.16 2zm.26 5.56c.6-1.09 1.06-2.29 1.38-3.56h2.95a8.03 8.03 0 0 1-4.33 3.56zM16.36 14c.09-.64.14-1.31.14-2 0-.68-.05-1.35-.14-2h3.38a8.17 8.17 0 0 1 0 4h-3.38z"/></svg>',
        ];
        return $icons[$p] ?? '';
    }

    private function card($post_id, $featured = false) {
        $p = $post_id;
        $title = get_the_title($p);
        $excerpt = has_excerpt($p) ? get_the_excerpt($p) : wp_trim_words(wp_strip_all_tags(get_post_field('post_content',$p)), 26);
        $img = get_the_post_thumbnail_url($p, $featured ? 'large' : 'medium_large');
        $subtitle = $this->get($p,'subtitle');
        $badge = $this->get($p,'badge');
        $price = $this->get($p,'price');
        $price_note = $this->get($p,'price_note');
        $buy_url = $this->get($p,'buy_url');
        $buy_label = $this->get($p,'buy_label','Kopen');
        $demo_url = $this->get($p,'demo_url');
        $demo_label = $this->get($p,'demo_label','Bekijk demo');
        $platforms = (array) get_post_meta($p, self::META['platforms'], true);
        $features = array_filter(array_map('trim', preg_split('/\r\n|\r|\n/', (string)$this->get($p,'features'))));
        $accent = $this->get($p,'accent','#6ee7b7');
        $gallery = array_filter(array_map('intval', explode(',', (string)$this->get($p,'gallery'))));
        $android = $this->get($p,'android_url'); $ios = $this->get($p,'ios_url'); $web = $this->get($p,'web_url');
        $permalink = get_permalink($p);
        $style = '--dda-accent:' . esc_attr($accent) . ';';
        ob_start(); ?>
        <article class="dda-card <?php echo $featured ? 'is-featured' : ''; ?>" style="<?php echo $style; ?>">
            <div class="dda-card-media">
                <?php if ($img): ?><img src="<?php echo esc_url($img); ?>" alt="<?php echo esc_attr($title); ?>" loading="lazy"><?php else: ?><div class="dda-card-placeholder"><span><?php echo esc_html(mb_substr($title,0,1)); ?></span></div><?php endif; ?>
                <?php if ($badge): ?><span class="dda-badge"><?php echo esc_html($badge); ?></span><?php endif; ?>
                <div class="dda-platforms">
                    <?php foreach (['android','ios','web'] as $pl): if (in_array($pl,$platforms)): ?><span class="dda-platform" title="<?php echo esc_attr(ucfirst($pl)); ?>"><?php echo $this->platform_icon($pl); ?><i><?php echo $pl==='ios'?'iOS':ucfirst($pl); ?></i></span><?php endif; endforeach; ?>
                </div>
            </div>
            <div class="dda-card-body">
                <div class="dda-card-top">
                    <p class="dda-eyebrow">Digital Dope Advisors</p>
                    <h3 class="dda-title"><?php echo esc_html($title); ?></h3>
                    <?php if ($subtitle): ?><p class="dda-subtitle"><?php echo esc_html($subtitle); ?></p><?php endif; ?>
                    <?php if ($excerpt): ?><p class="dda-excerpt"><?php echo esc_html($excerpt); ?></p><?php endif; ?>
                </div>
                <?php if ($features): ?><ul class="dda-features"><?php foreach (array_slice($features,0,6) as $f): ?><li><span class="dda-check">✓</span><?php echo esc_html($f); ?></li><?php endforeach; ?></ul><?php endif; ?>
                <?php if ($gallery): ?>
                    <div class="dda-shots" aria-label="Screenshots">
                        <?php foreach (array_slice($gallery,0,4) as $gid): $g = wp_get_attachment_image_url($gid,'medium'); $gf = wp_get_attachment_image_url($gid,'large'); if($g): ?><button class="dda-shot" data-full="<?php echo esc_url($gf ?: $g); ?>" aria-label="Bekijk screenshot"><img src="<?php echo esc_url($g); ?>" alt="" loading="lazy"></button><?php endif; endforeach; ?>
                    </div>
                <?php endif; ?>
                <div class="dda-store-row">
                    <?php if ($android): ?><a class="dda-store" href="<?php echo esc_url($android); ?>" target="_blank" rel="noopener">Android</a><?php endif; ?>
                    <?php if ($ios): ?><a class="dda-store" href="<?php echo esc_url($ios); ?>" target="_blank" rel="noopener">iOS</a><?php endif; ?>
                    <?php if ($web): ?><a class="dda-store" href="<?php echo esc_url($web); ?>" target="_blank" rel="noopener">Webapp</a><?php endif; ?>
                </div>
                <div class="dda-card-footer">
                    <div class="dda-price-wrap">
                        <?php if ($price): ?><div class="dda-price"><?php echo esc_html($price); ?></div><?php endif; ?>
                        <?php if ($price_note): ?><div class="dda-price-note"><?php echo esc_html($price_note); ?></div><?php endif; ?>
                    </div>
                    <div class="dda-actions">
                        <?php if ($demo_url): ?><a class="dda-btn dda-btn-ghost" href="<?php echo esc_url($demo_url); ?>" target="_blank" rel="noopener"><?php echo esc_html($demo_label); ?></a><?php endif; ?>
                        <?php if ($buy_url): ?><a class="dda-btn dda-btn-primary" href="<?php echo esc_url($buy_url); ?>" target="_blank" rel="noopener"><?php echo esc_html($buy_label); ?></a><?php endif; ?>
                        <a class="dda-btn dda-btn-ghost" href="<?php echo esc_url($permalink); ?>">Details</a>
                    </div>
                </div>
            </div>
        </article>
        <?php return ob_get_clean();
    }

    public function shortcode($atts) {
        wp_enqueue_style('dda-app-showcase');
        wp_enqueue_script('dda-app-showcase');
        $atts = shortcode_atts([
            'limit' => -1,
            'platform' => '',
            'featured' => '',
            'ids' => '',
            'layout' => 'grid', // grid|tabs
            'menu' => '1',
        ], $atts, 'dda_apps');
        $args = [
            'post_type' => self::CPT,
            'posts_per_page' => intval($atts['limit']),
            'post_status' => 'publish',
            'orderby' => ['menu_order'=>'ASC','date'=>'DESC'],
            'order' => 'ASC',
        ];
        if (!empty($atts['ids'])) $args['post__in'] = array_filter(array_map('intval', explode(',', $atts['ids'])));
        if ($atts['featured'] !== '') $args['meta_query'][] = ['key'=>self::META['featured'],'value'=>'1'];
        if (!empty($atts['platform'])) $args['meta_query'][] = ['key'=>self::META['platforms'],'value'=>sanitize_text_field($atts['platform']),'compare'=>'LIKE'];
        $q = new WP_Query($args);
        if (!$q->have_posts()) return '<div class="dda-empty">Nog geen apps toegevoegd. Voeg ze toe via <strong>DDA Apps</strong> in WordPress.</div>';
        $posts = $q->posts;
        $active = 0;
        $requested = isset($_GET['dda_app']) ? sanitize_title(wp_unslash($_GET['dda_app'])) : '';
        if ($requested) { foreach ($posts as $i=>$pp) { if ($pp->post_name === $requested) { $active = $i; break; } } }
        ob_start(); ?>
        <section class="dda-showcase" data-layout="<?php echo esc_attr($atts['layout']); ?>">
            <div class="dda-head">
                <div>
                    <p class="dda-eyebrow">Digital Dope Advisors</p>
                    <h2 class="dda-heading">Apps & diensten</h2>
                    <p class="dda-lead">Kies een app en bekijk functies, platforms en aanbod.</p>
                </div>
            </div>
            <?php if ($atts['menu'] !== '0'): ?>
            <div class="dda-tabs" role="tablist" aria-label="Apps">
                <?php foreach ($posts as $i=>$pp): $is = $i===$active; $badge = $this->get($pp->ID,'badge'); ?>
                    <button class="dda-tab <?php echo $is?'is-active':''; ?>" role="tab" aria-selected="<?php echo $is?'true':'false'; ?>" aria-controls="dda-panel-<?php echo esc_attr($pp->ID); ?>" id="dda-tab-<?php echo esc_attr($pp->ID); ?>" data-target="dda-panel-<?php echo esc_attr($pp->ID); ?>" data-slug="<?php echo esc_attr($pp->post_name); ?>">
                        <span class="dda-tab-name"><?php echo esc_html(get_the_title($pp)); ?></span>
                        <?php if ($badge): ?><span class="dda-tab-badge"><?php echo esc_html($badge); ?></span><?php endif; ?>
                    </button>
                <?php endforeach; ?>
            </div>
            <?php endif; ?>
            <div class="dda-panels">
                <?php foreach ($posts as $i=>$pp): $is = $i===$active; ?>
                    <div class="dda-panel <?php echo $is?'is-active':''; ?>" role="tabpanel" id="dda-panel-<?php echo esc_attr($pp->ID); ?>" aria-labelledby="dda-tab-<?php echo esc_attr($pp->ID); ?>" <?php echo $is?'':'hidden'; ?>>
                        <?php echo $this->card($pp->ID, true); ?>
                    </div>
                <?php endforeach; ?>
            </div>
            <div class="dda-store-cats" aria-label="App stores">
                <div class="dda-store-cats-head">
                    <p class="dda-eyebrow">Downloads</p>
                    <h3 class="dda-store-cats-title">Android App Stores</h3>
                </div>
                <div class="dda-store-cat-grid">
                    <div class="dda-store-cat">
                        <div class="dda-store-cat-name">Android XAPK</div>
                        <div class="dda-store-cat-desc">Pakketten met app + OBB/data. Ondersteund: <code>.xapk</code>, <code>.zip</code>, <code>.bin</code> (met OBB-data).</div>
                    </div>
                </div>
            </div>
            <div class="dda-bottom-link"><a href="https://webadb.digitaldopeadvisors.com" target="_blank" rel="noopener">webadb.digitaldopeadvisors.com</a></div>
            <div class="dda-lightbox" id="ddaLightbox" aria-hidden="true"><button class="dda-lightbox-close" aria-label="Sluiten">×</button><img src="" alt=""></div>
        </section>
        <?php wp_reset_postdata(); return ob_get_clean();
    }

    public function shortcode_single($atts) {
        $atts = shortcode_atts(['id'=>0], $atts, 'dda_app');
        $id = intval($atts['id']);
        if (!$id) return '';
        wp_enqueue_style('dda-app-showcase'); wp_enqueue_script('dda-app-showcase');
        return '<div class="dda-showcase dda-single">'.$this->card($id, true).'</div>';
    }
}

new DDA_App_Showcase();

register_activation_hook(__FILE__, function() {
    if (!post_type_exists('dda_app')) {
        // Register minimally for activation context.
        register_post_type('dda_app', ['public'=>true]);
    }
    $existing = get_posts(['post_type'=>'dda_app','name'=>'dda-live-transit','post_status'=>'any','numberposts'=>1,'fields'=>'ids']);
    if (!empty($existing)) return;
    $id = wp_insert_post([
        'post_type' => 'dda_app',
        'post_status' => 'publish',
        'post_title' => 'DDA Live Transit',
        'post_name' => 'dda-live-transit',
        'post_excerpt' => 'Volg openbaar vervoer live op de kaart. Start met lijn 42 (Brugge – Breskens) en schaalbaar naar NL/BE/EU.',
        'post_content' => "DDA Live Transit toont realtime voertuigposities op een duidelijke kaart. Ideaal om snel te zien waar je bus of tram zich bevindt.\n\nDe app start met lijn 42 (Brugge – Breskens) en is technisch voorbereid om uit te groeien naar meer lijnen en regio’s in Nederland, België en Europa.",
        'menu_order' => 0,
    ]);
    if (is_wp_error($id) || !$id) return;
    $meta = [
        '_dda_subtitle' => 'Realtime openbaar vervoer op de kaart',
        '_dda_platforms' => ['android','web'],
        '_dda_price' => 'Op aanvraag',
        '_dda_price_note' => 'Licentie / white-label / maatwerk mogelijk',
        '_dda_buy_url' => 'mailto:info@digitaldopeadvisors.com?subject=DDA%20Live%20Transit%20aanvraag',
        '_dda_buy_label' => 'Vraag aan',
        '_dda_demo_url' => 'https://transit.dda.network',
        '_dda_demo_label' => 'Open webapp',
        '_dda_badge' => 'Live',
        '_dda_features' => "Realtime voertuigposities op de kaart\nLijn 42 Brugge – Breskens\nSchaalbaar naar NL/BE/EU\nGTFS-Realtime / OVapi\nPrivacyvriendelijk (locatie optioneel)\nAndroid app + webweergave",
        '_dda_android_url' => 'https://github.com/Deus73/DDA-Live-Transit/releases/download/v1.0.25/dda-live-transit-v1.0.25.apk',
        '_dda_web_url' => 'https://transit.dda.network',
        '_dda_featured' => '1',
        '_dda_accent' => '#4de3c1',
    ];
    foreach ($meta as $k=>$v) update_post_meta($id, $k, $v);
});
