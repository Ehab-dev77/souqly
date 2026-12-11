-- A two-level category tree. Slugs are the public identifier: they appear in URLs and in
-- the API, so they must not change even if a display name is reworded.

INSERT INTO categories (slug, name_en, name_ar, sort_order) VALUES
    ('vehicles',    'Vehicles',          'مركبات',        1),
    ('properties',  'Properties',        'عقارات',        2),
    ('electronics', 'Electronics',       'إلكترونيات',    3),
    ('home',        'Home & Furniture',  'المنزل والأثاث', 4),
    ('jobs',        'Jobs',              'وظائف',         5)
ON CONFLICT (slug) DO NOTHING;

INSERT INTO categories (parent_id, slug, name_en, name_ar, sort_order)
SELECT p.id, v.slug, v.name_en, v.name_ar, v.sort_order
FROM (VALUES
    ('vehicles',    'cars',         'Cars',              'سيارات',          1),
    ('vehicles',    'motorcycles',  'Motorcycles',       'دراجات نارية',    2),
    ('vehicles',    'spare-parts',  'Spare Parts',       'قطع غيار',        3),
    ('properties',  'apartments',   'Apartments',        'شقق',             1),
    ('properties',  'villas',       'Villas',            'فيلات',           2),
    ('properties',  'land',         'Land',              'أراضي',           3),
    ('electronics', 'mobiles',      'Mobile Phones',     'موبايلات',        1),
    ('electronics', 'laptops',      'Laptops',           'لابتوبات',        2),
    ('electronics', 'tv-audio',     'TV & Audio',        'تليفزيون وصوت',   3),
    ('home',        'furniture',    'Furniture',         'أثاث',            1),
    ('home',        'appliances',   'Appliances',        'أجهزة منزلية',    2),
    ('jobs',        'full-time',    'Full Time',         'دوام كامل',       1),
    ('jobs',        'part-time',    'Part Time',         'دوام جزئي',       2)
) AS v(parent_slug, slug, name_en, name_ar, sort_order)
JOIN categories p ON p.slug = v.parent_slug
ON CONFLICT (slug) DO NOTHING;
