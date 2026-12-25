#[cfg(test)]
mod tests {
    use super::super::{TemplateDayIn, validate_template_days};
    use uuid::Uuid;

    fn days(weekdays: &[i32]) -> Vec<TemplateDayIn> {
        weekdays
            .iter()
            .map(|weekday| TemplateDayIn {
                weekday: *weekday,
                plan_id: Uuid::new_v4(),
                fields: Default::default(),
            })
            .collect()
    }

    #[test]
    fn template_accepts_any_one_to_seven_days() {
        assert!(validate_template_days(&days(&[2])).is_ok());
        assert!(validate_template_days(&days(&[1, 2, 3, 4, 5, 6, 7])).is_ok());
        assert!(validate_template_days(&days(&[6, 7])).is_ok());
    }

    #[test]
    fn template_allows_two_sessions_same_day() {
        // Rano klub + wieczorem siłownia publiczna tego samego dnia.
        assert!(validate_template_days(&days(&[1, 1, 3, 3, 5, 5])).is_ok());
    }

    #[test]
    fn template_rejects_empty_and_out_of_range() {
        assert!(validate_template_days(&days(&[])).is_err());
        assert!(validate_template_days(&days(&[0])).is_err());
        assert!(validate_template_days(&days(&[8])).is_err());
    }
}
